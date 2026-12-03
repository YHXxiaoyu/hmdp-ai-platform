package com.hmdp.service.storage;

/**
 * 文件存储抽象。
 *
 * 业务只依赖「存」和「删」两个动作：
 * - local：写本机目录，返回 /blogs/... 相对路径
 * - oss：写阿里云 OSS，返回可直接访问的 https URL
 *
 * 以后换 MinIO / S3 / 七牛，只需要再加一个实现类，Controller 不动。
 */
public interface FileStorage {

    /**
     * 保存文件。
     *
     * @param content          文件字节
     * @param originalFilename 原始文件名，用来取后缀
     * @param contentType      MIME 类型，OSS 会用它设置 Content-Type
     * @return 前端可直接使用的路径或 URL
     */
    String store(byte[] content, String originalFilename, String contentType);

    /** 删除文件；路径不存在或已被删除时静默成功 */
    void delete(String pathOrKey);
}