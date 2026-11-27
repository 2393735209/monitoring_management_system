package com.ruoyi.system.task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.IRecordSessionService;
import com.ruoyi.system.service.ISysConfigService;

/**
 * 录像保留策略清理
 *
 * 每天凌晨 2 点执行（cron 可通过 record.clean-cron 覆盖，方便联调时改快）：
 * 1. 归档区：删掉超过保留天数的 COMPLETED 记录及其 mp4 / 缩略图；
 * 2. ZLM 临时区：只清 7 天前的日期目录，正常搬运走的文件本来就已经不在了。
 *
 * 保留天数读 sys_config 的 record.keepDays，读不到就用默认 7 天。
 *
 * @author exam
 */
@Component
public class RecordCleanTask
{
    private static final Logger log = LoggerFactory.getLogger(RecordCleanTask.class);

    private static final String CONFIG_KEY_KEEP_DAYS = "record.keepDays";

    private static final int DEFAULT_KEEP_DAYS = 7;

    /** ZLM 临时区固定只留 7 天，属于失败残留，不跟归档区共用配置 */
    private static final int TEMP_KEEP_DAYS = 7;

    @Autowired
    private IRecordSessionService recordSessionService;

    @Autowired
    private ISysConfigService configService;

    @Value("${record.root-path}")
    private String recordRootPath;

    @Value("${zlm.record-root}")
    private String zlmRecordRoot;

    @Scheduled(cron = "${record.clean-cron:0 0 2 * * ?}")
    public void cleanExpiredRecords()
    {
        int keepDays = resolveKeepDays();
        Date deadline = daysAgo(keepDays);

        List<RecordSession> expired = recordSessionService.list(
                new LambdaQueryWrapper<RecordSession>()
                        .eq(RecordSession::getStatus, "COMPLETED")
                        .lt(RecordSession::getStartTime, deadline));

        int deletedFiles = 0;
        for (RecordSession record : expired)
        {
            if (deleteArchiveFile(record.getFilePath()))
            {
                deletedFiles++;
            }
            deleteArchiveFile(record.getThumbPath());
        }

        if (!expired.isEmpty())
        {
            List<Long> ids = expired.stream().map(RecordSession::getId).collect(Collectors.toList());
            recordSessionService.removeByIds(ids);
        }
        log.info("录像清理：保留 {} 天，删除 {} 条记录、{} 个 mp4", keepDays, expired.size(), deletedFiles);

        cleanZlmTempFiles();
    }

    /** 保留天数：优先读 sys_config，非法值回落到默认 */
    private int resolveKeepDays()
    {
        String value = configService.selectConfigByKey(CONFIG_KEY_KEEP_DAYS);
        if (StringUtils.isNotEmpty(value))
        {
            try
            {
                int days = Integer.parseInt(value.trim());
                if (days > 0)
                {
                    return days;
                }
            }
            catch (NumberFormatException e)
            {
                log.warn("sys_config 里的 {} 不是合法数字：{}", CONFIG_KEY_KEEP_DAYS, value);
            }
        }
        return DEFAULT_KEEP_DAYS;
    }

    /** 删归档区文件，路径是相对 record.root-path 的 */
    private boolean deleteArchiveFile(String relativePath)
    {
        if (StringUtils.isEmpty(relativePath))
        {
            return false;
        }
        try
        {
            return Files.deleteIfExists(Paths.get(recordRootPath + relativePath));
        }
        catch (IOException e)
        {
            log.warn("删除归档文件失败 {}：{}", relativePath, e.getMessage());
            return false;
        }
    }

    /** 清 ZLM 临时区里过期的日期目录 */
    private void cleanZlmTempFiles()
    {
        Path liveRoot = Paths.get(zlmRecordRoot, "live");
        if (!Files.isDirectory(liveRoot))
        {
            return;
        }
        long deadline = daysAgo(TEMP_KEEP_DAYS).getTime();
        List<Path> streamDirs = new ArrayList<>();
        try (Stream<Path> streams = Files.list(liveRoot))
        {
            streamDirs = streams.filter(Files::isDirectory).collect(Collectors.toList());
        }
        catch (IOException e)
        {
            log.warn("扫描 ZLM 临时目录失败：{}", e.getMessage());
            return;
        }

        for (Path streamDir : streamDirs)
        {
            List<Path> dateDirs = new ArrayList<>();
            try (Stream<Path> dates = Files.list(streamDir))
            {
                dateDirs = dates.filter(Files::isDirectory)
                        .filter(d -> d.toFile().lastModified() < deadline)
                        .collect(Collectors.toList());
            }
            catch (IOException e)
            {
                continue;
            }
            for (Path dateDir : dateDirs)
            {
                deleteDirectory(dateDir);
                log.info("清理 ZLM 临时目录：{}", dateDir);
            }
        }
    }

    /** 递归删目录，失败只打日志 */
    private void deleteDirectory(Path dir)
    {
        try (Stream<Path> walk = Files.walk(dir))
        {
            List<Path> paths = walk.sorted(Comparator.reverseOrder()).collect(Collectors.toList());
            for (Path path : paths)
            {
                Files.deleteIfExists(path);
            }
        }
        catch (IOException e)
        {
            log.warn("删除目录失败 {}：{}", dir, e.getMessage());
        }
    }

    private Date daysAgo(int days)
    {
        return Date.from(LocalDate.now().minusDays(days)
                .atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
