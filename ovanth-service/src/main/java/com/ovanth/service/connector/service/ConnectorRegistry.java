package com.ovanth.service.connector.service;

import com.ovanth.service.connector.adapter.ConnectorAdapter;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 静态注册表: 启动时 Spring 把所有 {@link ConnectorAdapter} bean 收上来,
 * 按 {@link ConnectorAdapter#type()} 索引, 业务线 invoke 时按 type 取 adapter。
 */
@Component
public class ConnectorRegistry {

    private final Map<String, ConnectorAdapter> byType;

    public ConnectorRegistry(List<ConnectorAdapter> adapters) {
        Map<String, ConnectorAdapter> map = new HashMap<>();
        for (ConnectorAdapter a : adapters) {
            map.put(a.type().toUpperCase(), a);
        }
        this.byType = Map.copyOf(map);
    }

    public Optional<ConnectorAdapter> get(String type) {
        if (type == null) return Optional.empty();
        return Optional.ofNullable(byType.get(type.trim().toUpperCase()));
    }

    public boolean supports(String type) {
        return type != null && byType.containsKey(type.trim().toUpperCase());
    }

    public List<String> supportedTypes() {
        return List.copyOf(byType.keySet());
    }
}
