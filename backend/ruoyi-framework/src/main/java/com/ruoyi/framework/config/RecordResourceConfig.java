package com.ruoyi.framework.config;

import java.nio.file.Paths;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 归档录像的静态资源映射
 *
 * 把 /record/** 映射到 record.root-path，前端直接 <video src="/record/2026/11/24/A101/xxx.mp4">。
 * Spring 的 ResourceHttpRequestHandler 默认支持 Range 请求，进度条拖动可用。
 * 另外需要在 SecurityConfig 里放行 /record/**，否则会被鉴权拦掉。
 *
 * @author exam
 */
@Configuration
public class RecordResourceConfig implements WebMvcConfigurer
{
    @Value("${record.root-path}")
    private String recordRootPath;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry)
    {
        // toUri() 会自动处理盘符和尾斜杠，跨平台也不怕
        String location = Paths.get(recordRootPath).toUri().toString();
        registry.addResourceHandler("/record/**").addResourceLocations(location);
    }
}
