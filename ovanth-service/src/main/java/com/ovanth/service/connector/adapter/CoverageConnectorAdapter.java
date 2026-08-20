package com.ovanth.service.connector.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ovanth.service.connector.domain.ConnectorConfig;
import com.ovanth.service.connector.domain.ConnectorException;
import com.ovanth.service.connector.dto.ConnectorDataItem;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.DocumentBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * 覆盖率报告适配器（JaCoCo XML + 支持本地路径）。
 *
 * 配置 (configJson):
 *   {
 *     "reportPath": "local:classpath:/jacoco/report.xml",  // local:<file> / classpath:<file> / http(s) URL
 *     "packageFilter": ["com.example"],
 *     "classFilter":   ["*Service"]
 *   }
 *
 * 凭证: 通常不需要（local / 内部 Jenkins）。
 * 如果 reportPath 是 https://, 用 http 取。
 *
 * range 输入可选:
 *   { "packageFilter": [...], "classFilter": [...] }
 */
@Component
public class CoverageConnectorAdapter implements ConnectorAdapter {

    private final RestTemplate http;
    private final ObjectMapper objectMapper;

    public CoverageConnectorAdapter(@Qualifier("connectorRestTemplate") RestTemplate http,
                                   ObjectMapper objectMapper) {
        this.http = http;
        this.objectMapper = objectMapper;
    }

    @Override
    public String type() { return "COVERAGE"; }

    @Override
    public List<ConnectorDataItem> fetch(ConnectorConfig cfg, JsonNode range, String externalVersion, int limit)
            throws Exception {
        JsonNode cfgNode = objectMapper.readTree(cfg.getConfigJson());
        String reportPath = textOr(cfgNode, "reportPath", null);
        if (reportPath == null) {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "reportPath");
        }
        byte[] xmlBytes;
        if (reportPath.startsWith("local:") || reportPath.startsWith("classpath:")) {
            String real = reportPath.substring(reportPath.indexOf(':') + 1);
            if (reportPath.startsWith("classpath:")) {
                try (var in = getClass().getClassLoader().getResourceAsStream(real)) {
                    if (in == null) throw ConnectorException.configInvalid(cfg.getConnectorId(), "reportPath (classpath not found)");
                    xmlBytes = in.readAllBytes();
                }
            } else {
                try (var in = new java.io.FileInputStream(real)) {
                    xmlBytes = in.readAllBytes();
                }
            }
        } else if (reportPath.startsWith("http://") || reportPath.startsWith("https://")) {
            URI uri = UriComponentsBuilder.fromHttpUrl(reportPath).build(true).toUri();
            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.ACCEPT, "application/xml, text/xml, */*");
            try {
                ResponseEntity<byte[]> resp = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
                if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                    throw ConnectorException.upstreamFailure(cfg.getConnectorId(), resp.getStatusCode().value(), "empty");
                }
                xmlBytes = resp.getBody();
            } catch (HttpStatusCodeException hce) {
                throw ConnectorException.upstreamFailure(cfg.getConnectorId(), hce.getStatusCode().value(), hce.getResponseBodyAsString());
            }
        } else {
            throw ConnectorException.configInvalid(cfg.getConnectorId(), "reportPath (must start with local:/classpath:/http(s)://)");
        }

        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        dbf.setXIncludeAware(false);
        dbf.setExpandEntityReferences(false);
        DocumentBuilder db = dbf.newDocumentBuilder();
        Document doc = db.parse(new java.io.ByteArrayInputStream(xmlBytes));
        Element root = doc.getDocumentElement();

        List<ConnectorDataItem> out = new ArrayList<>();
        NodeList packages = root.getElementsByTagName("package");
        for (int i = 0; i < packages.getLength() && out.size() < limit; i++) {
            Element pkg = (Element) packages.item(i);
            String pkgName = pkg.getAttribute("name");
            if (!passesPackageFilter(range, cfgNode, pkgName)) continue;
            NodeList classes = pkg.getElementsByTagName("class");
            for (int j = 0; j < classes.getLength() && out.size() < limit; j++) {
                Element cls = (Element) classes.item(j);
                String className = cls.getAttribute("name");
                if (!passesClassFilter(range, cfgNode, className)) continue;
                NodeList methods = cls.getElementsByTagName("method");
                StringBuilder content = new StringBuilder();
                content.append("class: ").append(className).append('\n');
                for (int k = 0; k < methods.getLength(); k++) {
                    Element m = (Element) methods.item(k);
                    String name = m.getAttribute("name");
                    String signature = firstLine(m.getAttribute("desc"));
                    Element counter = (Element) m.getElementsByTagName("counter").item(0);
                    int covered = 0, missed = 0;
                    if (counter != null) {
                        covered = Integer.parseInt(counter.getAttribute("covered"));
                        missed   = Integer.parseInt(counter.getAttribute("missed"));
                    }
                    int total = covered + missed;
                    double pct = total == 0 ? 0d : (covered * 100.0 / total);
                    content.append("  - ").append(name).append("  ")
                            .append(String.format("%.1f", pct)).append("% (").append(covered).append("/").append(total).append(")\n");
                }
                String raw;
                try {
                    raw = objectMapper.writeValueAsString(methodsToJson(cls));
                } catch (Exception ex) {
                    raw = "{}";
                }
                out.add(new ConnectorDataItem("COVERAGE_METHOD", className + "@" + pkgName,
                        className + "（" + pkgName + "）", content.toString().trim(),
                        externalVersion, null, raw));
            }
        }
        return out;
    }

    private NodeList methodsToJson(Element cls) {
        return cls.getElementsByTagName("method");
    }

    private String firstLine(String s) {
        if (s == null) return "";
        int idx = s.indexOf('(');
        return idx < 0 ? s : s.substring(0, idx);
    }

    private boolean passesPackageFilter(JsonNode range, JsonNode cfgNode, String pkg) {
        JsonNode f = combinedFilter(range, cfgNode, "packageFilter");
        if (f == null) return true;
        for (JsonNode n : f) if (pkg.startsWith(n.asText())) return true;
        return false;
    }

    private boolean passesClassFilter(JsonNode range, JsonNode cfgNode, String cls) {
        JsonNode f = combinedFilter(range, cfgNode, "classFilter");
        if (f == null) return true;
        String shortName = cls.contains(".") ? cls.substring(cls.lastIndexOf('.') + 1) : cls;
        for (JsonNode n : f) {
            String pattern = n.asText();
            if (pattern.endsWith("*") && shortName.startsWith(pattern.substring(0, pattern.length() - 1))) return true;
            if (shortName.equals(pattern)) return true;
            if (cls.endsWith("." + pattern)) return true;
        }
        return false;
    }

    private JsonNode combinedFilter(JsonNode range, JsonNode cfg, String key) {
        JsonNode r = range != null ? range.get(key) : null;
        JsonNode c = cfg.get(key);
        if (r != null && r.isArray()) return r;
        return c;
    }

    private String textOr(JsonNode n, String key, String def) {
        if (n == null || !n.hasNonNull(key)) return def;
        return n.get(key).asText();
    }
}
