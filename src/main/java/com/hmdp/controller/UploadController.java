package com.hmdp.controller;

import cn.hutool.core.util.StrUtil;
import com.hmdp.common.Result;
import com.hmdp.service.storage.FileStorage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;

/**
 * 图片上传。
 *
 * 存储位置由 storage.type 决定，Controller 不关心是本地还是 OSS。
 */
@Slf4j
@RestController
@RequestMapping("upload")
public class UploadController {

    /** 只允许图片后缀，防止上传脚本或可执行文件 */
    private static final Set<String> ALLOWED_SUFFIX =
            Set.of("jpg", "jpeg", "png", "gif", "webp");

    /** 单张图片上限 5MB */
    private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

    @Resource
    private FileStorage fileStorage;

    @PostMapping("blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        if (image == null || image.isEmpty()) {
            return Result.fail("请选择要上传的图片");
        }
        if (image.getSize() > MAX_SIZE_BYTES) {
            return Result.fail("图片不能超过 5MB");
        }

        String originalFilename = image.getOriginalFilename();
        String suffix = StrUtil.subAfter(originalFilename, ".", true);
        if (StrUtil.isBlank(suffix) || !ALLOWED_SUFFIX.contains(suffix.toLowerCase())) {
            return Result.fail("只支持 jpg/jpeg/png/gif/webp 图片");
        }

        try {
            String path = fileStorage.store(
                    image.getBytes(), originalFilename, image.getContentType());
            log.debug("文件上传成功，{}", path);
            return Result.ok(path);
        } catch (IOException e) {
            throw new RuntimeException("文件上传失败", e);
        }
    }

    @GetMapping("/blog/delete")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        fileStorage.delete(filename);
        return Result.ok();
    }
}