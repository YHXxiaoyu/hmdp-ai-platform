package com.hmdp.service.storage;

import cn.hutool.core.util.StrUtil;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.ObjectMetadata;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.UUID;

/**
 * 阿里云 OSS 实现。
 *
 * 和安心保的区别：
 * - 安心保的理赔材料是私有的，下载统一走 Java 鉴权接口
 * - 店铺与笔记图片要直接展示，所以上传后把对象设为 public-read
 *
 * storage.type=oss 时启用；四项配置缺一项就启动失败，
 * 避免运行到上传时才报错。
 */
@Component
@ConditionalOnProperty(name = "storage.type", havingValue = "oss")
public class OssFileStorage implements FileStorage {

    private final OSS client;
    private final String bucket;
    private final String endpointHost;
    private final String publicBaseUrl;
    private final String keyPrefix;
    private final boolean publicRead;

    public OssFileStorage(
            @Value("${storage.oss.endpoint}") String endpoint,
            @Value("${storage.oss.bucket}") String bucket,
            @Value("${storage.oss.access-key-id}") String accessKeyId,
            @Value("${storage.oss.access-key-secret}") String accessKeySecret,
            @Value("${storage.oss.public-base-url:}") String publicBaseUrl,
            @Value("${storage.oss.key-prefix:hmdp/}") String keyPrefix,
            @Value("${storage.oss.public-read:true}") boolean publicRead) {

        if (StrUtil.hasBlank(endpoint, bucket, accessKeyId, accessKeySecret)) {
            throw new IllegalStateException(
                    "OSS 配置缺失，请检查 .env 里的 OSS_ENDPOINT / OSS_BUCKET / "
                            + "OSS_ACCESS_KEY_ID / OSS_ACCESS_KEY_SECRET");
        }

        this.client = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
        this.bucket = bucket;
        this.endpointHost = endpoint.replaceFirst("^https?://", "")
                .replaceAll("/+$", "");
        this.publicBaseUrl = StrUtil.removeSuffix(
                publicBaseUrl == null ? "" : publicBaseUrl, "/");
        this.keyPrefix = normalizePrefix(keyPrefix);
        this.publicRead = publicRead;
    }

    @Override
    public String store(byte[] content, String originalFilename, String contentType) {
        String suffix = suffixOf(originalFilename);
        String name = UUID.randomUUID().toString();
        int hash = name.hashCode();
        int d1 = hash & 0xF;
        int d2 = (hash >> 4) & 0xF;

        String key = keyPrefix + "blogs/" + d1 + "/" + d2 + "/" + name + "." + suffix;

        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType(
                StrUtil.isBlank(contentType) ? "application/octet-stream" : contentType);
        metadata.setContentLength(content.length);

        client.putObject(bucket, key,
                new ByteArrayInputStream(content), metadata);

        if (publicRead) {
            // 单对象公共读：bucket 本身可以是私有的
            client.setObjectAcl(bucket, key, CannedAccessControlList.PublicRead);
        }

        return buildUrl(key);
    }

    @Override
    public void delete(String pathOrKey) {
        if (StrUtil.isBlank(pathOrKey)) {
            return;
        }
        String key = toKey(pathOrKey);
        if (StrUtil.isNotBlank(key)) {
            client.deleteObject(bucket, key);
        }
    }

    @PreDestroy
    public void shutdown() {
        client.shutdown();
    }

    /** 有自定义域名用自定义域名，否则按 bucket.endpoint 拼 */
    private String buildUrl(String key) {
        if (StrUtil.isNotBlank(publicBaseUrl)) {
            return publicBaseUrl + "/" + key;
        }
        return "https://" + bucket + "." + endpointHost + "/" + key;
    }

    /**
     * 把「完整 URL / 带斜杠的路径 / 纯 key」统一还原成 OSS key。
     * 删除接口可能收到上传时返回的任意一种形式。
     */
    private String toKey(String pathOrKey) {
        String key = pathOrKey;
        if (StrUtil.isNotBlank(publicBaseUrl) && key.startsWith(publicBaseUrl)) {
            key = key.substring(publicBaseUrl.length());
        } else if (key.startsWith("http")) {
            int scheme = key.indexOf("://");
            int slash = key.indexOf('/', scheme + 3);
            if (slash < 0) {
                return null;
            }
            key = key.substring(slash + 1);
        }
        key = StrUtil.removePrefix(key, "/");
        if (!key.startsWith(keyPrefix)) {
            key = keyPrefix + key;
        }
        return key;
    }

    private String suffixOf(String originalFilename) {
        String suffix = StrUtil.subAfter(originalFilename, ".", true);
        if (StrUtil.isBlank(suffix)) {
            throw new IllegalArgumentException("文件缺少后缀");
        }
        return suffix.toLowerCase();
    }

    private static String normalizePrefix(String prefix) {
        if (StrUtil.isBlank(prefix)) {
            return "";
        }
        return prefix.endsWith("/") ? prefix : prefix + "/";
    }
}