package cc.shturl.wa.demo.service;

import cc.shturl.wa.common.exception.BusinessException;
import cc.shturl.wa.demo.dto.resp.DailyPortraitResp;
import cc.shturl.wa.demo.entity.CustomerTypes;
import cc.shturl.wa.demo.entity.GameRooms;
import cc.shturl.wa.demo.entity.Matches;
import cc.shturl.wa.demo.entity.PublicDailyPortraits;
import cc.shturl.wa.demo.entity.User;
import cc.shturl.wa.demo.mapper.CustomerTypesMapper;
import cc.shturl.wa.demo.mapper.GameRoomsMapper;
import cc.shturl.wa.demo.mapper.MatchesMapper;
import cc.shturl.wa.demo.mapper.PublicDailyPortraitsMapper;
import cc.shturl.wa.demo.mapper.UserMapper;
import cc.shturl.wa.demo.service.support.DailyPortraitDates;
import cc.shturl.wa.demo.service.support.DailyPortraitPainter;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class DailyPortraitService {
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final String PUBLIC_PATH = "/images/daily-portraits/";

    private final PublicDailyPortraitsMapper portraitMapper;
    private final CustomerTypesMapper customerTypesMapper;
    private final GameRoomsMapper gameRoomsMapper;
    private final MatchesMapper matchesMapper;
    private final GameEditionService gameEditionService;
    private final UserMapper userMapper;
    private final Clock clock;
    private final Path directory;

    @Autowired
    public DailyPortraitService(PublicDailyPortraitsMapper portraitMapper,
                                CustomerTypesMapper customerTypesMapper,
                                GameRoomsMapper gameRoomsMapper,
                                MatchesMapper matchesMapper,
                                GameEditionService gameEditionService,
                                UserMapper userMapper,
                                @Value("${app.daily-portrait.dir:uploads/daily-portraits}") String directory) {
        this(portraitMapper, customerTypesMapper, gameRoomsMapper, matchesMapper, gameEditionService, userMapper,
                DailyPortraitDates.shanghaiClock(), Path.of(directory));
    }

    DailyPortraitService(PublicDailyPortraitsMapper portraitMapper,
                         CustomerTypesMapper customerTypesMapper,
                         GameRoomsMapper gameRoomsMapper,
                         MatchesMapper matchesMapper,
                         GameEditionService gameEditionService,
                         UserMapper userMapper,
                         Clock clock,
                         Path directory) {
        this.portraitMapper = portraitMapper;
        this.customerTypesMapper = customerTypesMapper;
        this.gameRoomsMapper = gameRoomsMapper;
        this.matchesMapper = matchesMapper;
        this.gameEditionService = gameEditionService;
        this.userMapper = userMapper;
        this.clock = clock;
        this.directory = directory.toAbsolutePath().normalize();
    }

    public List<DailyPortraitResp> listToday(Long userId) {
        requirePublic(userId);
        return portraitMapper.selectList(Wrappers.<PublicDailyPortraits>lambdaQuery()
                        .eq(PublicDailyPortraits::getBizDate, today())
                        .orderByDesc(PublicDailyPortraits::getId))
                .stream()
                .map(this::toResp)
                .toList();
    }

    @Transactional
    public DailyPortraitResp create(Long userId, Long customerTypeId, MultipartFile file) {
        requirePortraitCreator(userId);
        CustomerTypes customer = gameEditionService.requirePublicCustomer(customerTypeId);
        byte[] source = readUpload(file);
        byte[] painted = DailyPortraitPainter.paint(source);
        String fileName = UUID.randomUUID() + ".png";
        try {
            Files.createDirectories(directory);
            Files.write(directory.resolve(fileName), painted);
        } catch (IOException ex) {
            throw new BusinessException("顾客形象生成失败");
        }
        PublicDailyPortraits row = new PublicDailyPortraits();
        row.setCustomerTypeId(customer.getId());
        row.setImagePath(PUBLIC_PATH + fileName);
        row.setCreatedBy(userId);
        row.setBizDate(today());
        portraitMapper.insert(row);
        return toResp(row);
    }

    @Transactional
    public void delete(Long userId, Long portraitId) {
        requirePortraitCreator(userId);
        PublicDailyPortraits row = portraitMapper.selectById(portraitId);
        if (row == null || !today().equals(row.getBizDate())) {
            throw new BusinessException("这个今日形象不存在");
        }
        Long openRooms = gameRoomsMapper.selectCount(Wrappers.<GameRooms>lambdaQuery()
                .eq(GameRooms::getSelectedPortraitId, portraitId)
                .isNull(GameRooms::getClosedAt));
        if (openRooms != null && openRooms > 0) {
            throw new BusinessException("这个形象正在一局游戏里，先打完再删");
        }
        removeStored(row);
    }

    public PublicDailyPortraits requireToday(Long portraitId, Long customerTypeId) {
        PublicDailyPortraits row = portraitMapper.selectById(portraitId);
        if (row == null || !today().equals(row.getBizDate())) {
            throw new BusinessException("今天的顾客形象已经失效，请重新选择");
        }
        if (customerTypeId != null && !customerTypeId.equals(row.getCustomerTypeId())) {
            throw new BusinessException("顾客形象和效果不一致");
        }
        return row;
    }

    public String imageForNewMatch(GameRooms room) {
        if (room == null || room.getSelectedPortraitId() == null) {
            return null;
        }
        return requireToday(room.getSelectedPortraitId(), room.getSelectedCustomerId()).getImagePath();
    }

    @Transactional
    public void purgeExpired() {
        List<PublicDailyPortraits> expired = portraitMapper.selectList(Wrappers.<PublicDailyPortraits>lambdaQuery()
                .lt(PublicDailyPortraits::getBizDate, today()));
        for (PublicDailyPortraits row : expired) {
            if (liveMatchUses(row.getImagePath())) {
                continue;
            }
            clearFinishedMatchUrls(row.getImagePath());
            deleteFile(row.getImagePath());
            portraitMapper.deleteById(row.getId());
        }
    }

    private boolean liveMatchUses(String imagePath) {
        if (imagePath == null || imagePath.isBlank()) {
            return false;
        }
        Long count = matchesMapper.selectCount(Wrappers.<Matches>lambdaQuery()
                .eq(Matches::getPortraitImageUrl, imagePath)
                .eq(Matches::getStatus, 1));
        return count != null && count > 0;
    }

    private void clearFinishedMatchUrls(String imagePath) {
        matchesMapper.update(null, Wrappers.<Matches>lambdaUpdate()
                .eq(Matches::getPortraitImageUrl, imagePath)
                .ne(Matches::getStatus, 1)
                .set(Matches::getPortraitImageUrl, null));
    }

    private void removeStored(PublicDailyPortraits row) {
        deleteFile(row.getImagePath());
        portraitMapper.deleteById(row.getId());
    }

    private void deleteFile(String imagePath) {
        if (imagePath == null || !imagePath.startsWith(PUBLIC_PATH)) {
            return;
        }
        String name = imagePath.substring(PUBLIC_PATH.length());
        if (name.isBlank() || name.contains("/") || name.contains("\\") || name.contains("..")) {
            return;
        }
        try {
            Files.deleteIfExists(directory.resolve(name));
        } catch (IOException ignored) {
            // 文件已经不在时，名单仍然要清掉
        }
    }

    private DailyPortraitResp toResp(PublicDailyPortraits row) {
        CustomerTypes customer = customerTypesMapper.selectById(row.getCustomerTypeId());
        return new DailyPortraitResp(
                row.getId(),
                row.getCustomerTypeId(),
                customer == null ? null : customer.getCustomerCode(),
                customer == null ? null : customer.getCustomerName(),
                row.getImagePath(),
                customer == null ? null : customer.getEffectType(),
                customer == null ? null : customer.getEffectValue(),
                customer == null ? null : customer.getTriggerChance(),
                row.getBizDate());
    }

    private byte[] readUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请上传 jpg 或 png 照片");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException("照片不能超过 8MB");
        }
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        boolean image = type.equals("image/jpeg") || type.equals("image/png")
                || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png");
        if (!image) {
            throw new BusinessException("请上传 jpg 或 png 照片");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BusinessException("照片读取失败");
        }
    }

    private void requirePublic(Long userId) {
        if (!gameEditionService.isPublic(userId)) {
            throw new BusinessException("内部版不用准备顾客形象");
        }
    }

    private void requirePortraitCreator(Long userId) {
        requirePublic(userId);
        User user = userMapper.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getPortraitCreator())) {
            throw new BusinessException("这个账号不能生成今日顾客");
        }
    }

    private LocalDate today() {
        return DailyPortraitDates.today(clock);
    }
}
