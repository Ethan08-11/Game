package cc.shturl.wa.demo.controller;

import cc.shturl.wa.common.result.Result;
import cc.shturl.wa.demo.dto.resp.CustomerInfoResp;
import cc.shturl.wa.demo.dto.resp.DailyPortraitResp;
import cc.shturl.wa.demo.security.AuthTokenSupport;
import cc.shturl.wa.demo.service.CustomerService;
import cc.shturl.wa.demo.service.DailyPortraitService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerController {
    private final CustomerService customerService;
    private final DailyPortraitService dailyPortraitService;
    private final AuthTokenSupport authTokenSupport;

    @GetMapping("/current")
    public Result<CustomerInfoResp> getCurrentCustomer(@RequestHeader("Authorization") String authorization) {
        return Result.ok(customerService.getCurrentCustomer(authTokenSupport.requireUserIdFromAccessToken(authorization)));
    }

    @GetMapping
    public Result<List<CustomerInfoResp>> listCustomers(@RequestHeader("Authorization") String authorization) {
        return Result.ok(customerService.listCustomers(authTokenSupport.requireUserIdFromAccessToken(authorization)));
    }

    @GetMapping("/daily")
    public Result<List<DailyPortraitResp>> listDailyPortraits(@RequestHeader("Authorization") String authorization) {
        return Result.ok(dailyPortraitService.listToday(authTokenSupport.requireUserIdFromAccessToken(authorization)));
    }

    @PostMapping("/daily")
    public Result<DailyPortraitResp> createDailyPortrait(@RequestHeader("Authorization") String authorization,
                                                         @RequestParam("customerTypeId") Long customerTypeId,
                                                         @RequestParam("file") MultipartFile file) {
        return Result.ok(dailyPortraitService.create(
                authTokenSupport.requireUserIdFromAccessToken(authorization), customerTypeId, file));
    }

    @DeleteMapping("/daily/{portraitId}")
    public Result<Void> deleteDailyPortrait(@RequestHeader("Authorization") String authorization,
                                            @PathVariable("portraitId") Long portraitId) {
        dailyPortraitService.delete(authTokenSupport.requireUserIdFromAccessToken(authorization), portraitId);
        return Result.ok();
    }
}
