package com.aitrust.controller;

import com.aitrust.dto.ApiResponse;
import com.aitrust.service.BcosClientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 链健康检查。
 *
 * 两个路径指向同一个方法：
 *   /api/health      —— 契约文档里的名字，前端用这个
 *   /api/blockNumber —— 早期调试用的名字，保留兼容
 *
 * 返回 connected=true 说明链连通、SDK 正常、证书有效。
 * 这是联调第一步该测的接口，通了再往下做业务。
 */
@RestController
public class ChainController {

    private final BcosClientService bcosClientService;

    public ChainController(BcosClientService bcosClientService) {
        this.bcosClientService = bcosClientService;
    }

    @GetMapping({"/health", "/blockNumber"})
    public ApiResponse blockNumber() {
        Map<String, Object> data = new LinkedHashMap<>();
        try {
            long number = bcosClientService.getBlockNumber();
            data.put("connected", true);
            data.put("blockNumber", number);
            return ApiResponse.ok(data);
        } catch (Exception e) {
            data.put("connected", false);
            data.put("error", e.getMessage());
            // 链不可用属于外部依赖故障，用 503，前端据此显示"区块链未就绪"
            return ApiResponse.error(503, "区块链未就绪：" + e.getMessage(), data);
        }
    }
}
