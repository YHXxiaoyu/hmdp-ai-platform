package com.hmdp.controller;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import com.hmdp.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("upload")
public class UploadController {

    /** 上传根目录，来自配置 IMAGE_UPLOAD_DIR；默认值兼容原开发环境 */
    @Value("${IMAGE_UPLOAD_DIR:D:/nginx-hmdp/html/hmdp/imgs/}")
    private String imageUploadDir;

    /** 只允许图片后缀，防止上传脚本或可执行文件 */
    private static final Set<String> ALLOWED_SUFFIX = Set.of("jpg", "jpeg", "png", "gif", "webp");

    @PostMapping("blog")
    public Result uploadImage(@RequestParam("file") MultipartFile image) {
        try {
            // 获取原始文件名称
            String originalFilename = image.getOriginalFilename();
            // 校验后缀并生成新文件名；不合法返回 null
            String fileName = createNewFileName(originalFilename);
            if (fileName == null) {
                return Result.fail("只支持 jpg/jpeg/png/gif/webp 图片");
            }
            // 确保根目录存在
            File root = new File(imageUploadDir);
            if (!root.exists() && !root.mkdirs()) {
                return Result.fail("上传目录创建失败");
            }
            // 保存文件
            image.transferTo(new File(root, fileName));
            log.debug("文件上传成功，{}", fileName);
            return Result.ok(fileName);
        } catch (IOException e) {
            throw new RuntimeException("文件上传失败", e);
        }
    }

    @GetMapping("/blog/delete")
    public Result deleteBlogImg(@RequestParam("name") String filename) {
        File base = new File(imageUploadDir);
        File file = new File(base, filename);
        try {
            String basePath = base.getCanonicalPath();
            String filePath = file.getCanonicalPath();
            // 防止 ../../ 之类的路径穿越，只允许删除上传目录内的文件
            if (!filePath.startsWith(basePath + File.separator) || !file.exists() || file.isDirectory()) {
                return Result.fail("错误的文件名称");
            }
        } catch (IOException e) {
            return Result.fail("错误的文件名称");
        }
        FileUtil.del(file);
        return Result.ok();
    }

    private String createNewFileName(String originalFilename) {
        // 获取并校验后缀
        String suffix = StrUtil.subAfter(originalFilename, ".", true);
        if (StrUtil.isBlank(suffix) || !ALLOWED_SUFFIX.contains(suffix.toLowerCase())) {
            return null;
        }
        // 生成目录
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;
        // 判断目录是否存在
        File dir = new File(imageUploadDir, StrUtil.format("/blogs/{}/{}", d1, d2));
        if (!dir.exists()) {
            dir.mkdirs();
        }
        // 生成文件名
        return StrUtil.format("/blogs/{}/{}/{}.{}", d1, d2, name, suffix);
    }
}
