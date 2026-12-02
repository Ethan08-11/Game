package cc.shturl.wa.demo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
public class DailyPortraitResourceConfig implements WebMvcConfigurer {
    private final Path directory;

    public DailyPortraitResourceConfig(
            @Value("${app.daily-portrait.dir:uploads/daily-portraits}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        try {
            Files.createDirectories(directory);
        } catch (IOException ex) {
            throw new IllegalStateException("无法创建当日顾客形象目录", ex);
        }
        String location = directory.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/images/daily-portraits/**")
                .addResourceLocations(location)
                .setCachePeriod(3600);
    }
}
