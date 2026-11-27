package com.ruoyi.system.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Date;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.ICameraService;

/**
 * 录制中记录的实时状态填充
 *
 * 录制中的时长不存库（now - startTime），文件大小要读 ZLM 正在写入的那个文件。
 * 归档列表和大屏状态接口都要用，抽出来避免两处各写一遍。
 *
 * @author exam
 */
@Component
public class RecordLiveStateHelper
{
    private static final Logger log = LoggerFactory.getLogger(RecordLiveStateHelper.class);

    @Autowired
    private ICameraService cameraService;

    @Value("${zlm.record-root}")
    private String zlmRecordRoot;

    /** 只对 RECORDING 的记录生效；COMPLETED 的时长和大小直接用库里的值 */
    public void fill(RecordSession record)
    {
        if (record == null || !"RECORDING".equals(record.getStatus()) || record.getStartTime() == null)
        {
            return;
        }
        long seconds = (System.currentTimeMillis() - record.getStartTime().getTime()) / 1000;
        record.setDurationSec((int) Math.max(seconds, 0));

        Long size = readWritingFileSize(record);
        if (size != null)
        {
            record.setFileSize(size);
        }
    }

    /**
     * 读 ZLM 临时目录里正在写入的 mp4 大小。
     * 正在写入的文件名以点开头，只认这种，否则会读到目录里上一场遗留的旧录像。
     */
    public Long readWritingFileSize(RecordSession record)
    {
        Camera camera = cameraService.getById(record.getCameraId());
        if (camera == null || StringUtils.isEmpty(camera.getStreamId()))
        {
            return null;
        }
        Path dir = recordingDir(camera.getStreamId(), record.getStartTime());
        if (!Files.isDirectory(dir))
        {
            return null;
        }
        try (Stream<Path> files = Files.list(dir))
        {
            Optional<Path> latest = files
                    .filter(p -> {
                        String name = p.getFileName().toString();
                        return name.startsWith(".") && name.endsWith(".mp4");
                    })
                    .max(Comparator.comparingLong((Path p) -> p.toFile().lastModified()));
            return latest.map(p -> p.toFile().length()).orElse(null);
        }
        catch (IOException e)
        {
            log.warn("读取录制文件大小失败：{}", e.getMessage());
            return null;
        }
    }

    /** ZLM 录像目录：{zlm.record-root}/live/{streamId}/{yyyy-MM-dd}/ */
    public Path recordingDir(String streamId, Date startTime)
    {
        String date = new SimpleDateFormat("yyyy-MM-dd").format(startTime);
        return Paths.get(zlmRecordRoot, "live", streamId, date);
    }
}
