package com.hmdp.service.storage;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.UUID;

/**
 * 本地磁盘存储，保持原项目的行为：
 * 文件写到 IMAGE_UPLOAD_DIR，返回 /blogs/{d1}/{d2}/{uuid}.{ext}，
 * 由 nginx 的 /imgs 目录对外提供访问。
 *
 * storage.type 不配置或配成 local 时启用。
 */
@Component
@ConditionalOnProperty(name = "storage.type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorage implements FileStorage {

    @Value("${IMAGE_UPLOAD_DIR:D:/nginx-hmdp/html/hmdp/imgs/}")
    private String imageUploadDir;

    @Override
    public String store(byte[] content, String originalFilename, String contentType) {
        String suffix = suffixOf(originalFilename);
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;

        File dir = new File(imageUploadDir, StrUtil.format("/blogs/{}/{}", d1, d2));
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IllegalStateException("上传目录创建失败");
        }

        try {
            Files.write(new File(dir, name + "." + suffix).toPath(), content);
        } catch (IOException e) {
            throw new UncheckedIOException("文件写入失败", e);
        }
        return StrUtil.format("/blogs/{}/{}/{}.{}", d1, d2, name, suffix);
    }

    @Override
    public void delete(String pathOrKey) {
        // OSS 的完整 URL 不归本地存储管
        if (StrUtil.isBlank(pathOrKey) || pathOrKey.startsWith("http")) {
            return;
        }
        File base = new File(imageUploadDir);
        String relative = StrUtil.removePrefix(pathOrKey, "/");
        File file = new File(base, relative);
        try {
            String basePath = base.getCanonicalPath();
            String filePath = file.getCanonicalPath();
            // 防止 ../../ 之类的路径穿越，只允许删除上传目录内的文件
            if (!filePath.startsWith(basePath + File.separator)
                    || !file.exists() || file.isDirectory()) {
                return;
            }
        } catch (IOException e) {
            return;
        }
        FileUtil.del(file);
    }

    private String suffixOf(String originalFilename) {
        String suffix = StrUtil.subAfter(originalFilename, ".", true);
        if (StrUtil.isBlank(suffix)) {
            throw new IllegalArgumentException("文件缺少后缀");
        }
        return suffix.toLowerCase();
    }
}