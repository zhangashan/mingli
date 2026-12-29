package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/meta")
public class MetaController {
    private final MetaService meta;
    public MetaController(MetaService meta) { this.meta = meta; }

    @GetMapping("/birthplaces")
    public ApiResponse<List<Responses.Province>> birthplaces() { return ApiResponse.ok(meta.birthplaces()); }

    @GetMapping("/topics")
    public ApiResponse<List<Responses.TopicMeta>> topics() { return ApiResponse.ok(meta.topics()); }

    @GetMapping("/rules/version")
    public ApiResponse<Responses.RuleVersion> version() { return ApiResponse.ok(meta.ruleVersion()); }

    @GetMapping("/tiao-hou/matrix")
    public ApiResponse<List<Responses.TiaoHouCell>> tiaoHouMatrix() { return ApiResponse.ok(meta.tiaoHouMatrix()); }

    @GetMapping("/sanming/version")
    public ApiResponse<Sanming.Version> sanmingVersion() { return ApiResponse.ok(meta.sanmingVersion()); }

    @GetMapping("/meihua/version")
    public ApiResponse<Meihua.Version> meihuaVersion() { return ApiResponse.ok(meta.meihuaVersion()); }

    @GetMapping("/meihua/topics")
    public ApiResponse<List<Meihua.TopicInfo>> meihuaTopics() { return ApiResponse.ok(meta.meihuaTopics()); }

    @GetMapping("/meihua/trigrams")
    public ApiResponse<List<Meihua.TrigramInfo>> meihuaTrigrams() { return ApiResponse.ok(meta.meihuaTrigrams()); }

    @GetMapping("/liuyao/version")
    public ApiResponse<Liuyao.Version> liuyaoVersion() { return ApiResponse.ok(meta.liuyaoVersion()); }

    @GetMapping("/liuyao/topics")
    public ApiResponse<List<Liuyao.TopicInfo>> liuyaoTopics() { return ApiResponse.ok(meta.liuyaoTopics()); }

    @GetMapping("/liuyao/reference")
    public ApiResponse<Liuyao.Reference> liuyaoReference() { return ApiResponse.ok(meta.liuyaoReference()); }

    @GetMapping("/tiao-hou/version")
    public ApiResponse<Responses.RuleVersion> tiaoHouVersion() { return ApiResponse.ok(meta.tiaoHouVersion()); }
}
