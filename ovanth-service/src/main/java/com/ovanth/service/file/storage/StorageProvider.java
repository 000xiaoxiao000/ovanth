package com.ovanth.service.file.storage;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * 存储提供者 SPI（设计 §6.1）。实现类通过 Spring Bean 注册，由
 * {@link StorageProviderRegistry} 按 {@link #type()} 派发。
 *
 * <p>实现约定：</p>
 * <ul>
 *   <li>{@link #put} 必须流式计算 sha256 与实际字节数，返回 {@link StoredObject}</li>
 *   <li>{@link #open} / {@link #asResource} 必须校验 ref 归属，拒绝越界路径</li>
 *   <li>{@link #delete} 幂等，对象不存在时不得抛异常</li>
 * </ul>
 */
public interface StorageProvider {

    /** 存储类型标识，与 {@code ai_file.storage_type} 对应，例如 LOCAL / LOCAL_ABS / S3。 */
    String type();

    /** 写入内容并返回存储坐标（含落盘实测 size + sha256）。 */
    StoredObject put(StorageKey key, InputStream in, String contentType) throws IOException;

    /** 打开读取流。实现必须校验 ref 归属，拒绝越界路径。 */
    InputStream open(StoredObject ref) throws IOException;

    /** 供 HTTP 下载使用的 Resource 视图。 */
    Resource asResource(StoredObject ref);

    /** 幂等删除。对象不存在时不得抛异常。 */
    void delete(StoredObject ref) throws IOException;

    boolean exists(StoredObject ref);
}
