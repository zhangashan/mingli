package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import com.foresight.admin.ModuleSwitchService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/meta")
public class MetaController {
    private final MetaService meta;
    private final ModuleSwitchService modules;
    public MetaController(MetaService meta, ModuleSwitchService modules) { this.meta = meta; this.modules = modules; }

    @GetMapping("/birthplaces")
    public ApiResponse<List<Responses.Province>> birthplaces() { return ApiResponse.ok(meta.birthplaces()); }

    @GetMapping("/topics")
    public ApiResponse<List<Responses.TopicMeta>> topics() { modules.require(ModuleSwitchService.Module.BAZI); return ApiResponse.ok(meta.topics()); }

    @GetMapping("/rules/version")
    public ApiResponse<Responses.RuleVersion> version() { modules.require(ModuleSwitchService.Module.BAZI); return ApiResponse.ok(meta.ruleVersion()); }

    @GetMapping("/tiao-hou/matrix")
    public ApiResponse<List<Responses.TiaoHouCell>> tiaoHouMatrix() { modules.require(ModuleSwitchService.Module.QIONGTONG); return ApiResponse.ok(meta.tiaoHouMatrix()); }

    @GetMapping("/sanming/version")
    public ApiResponse<Sanming.Version> sanmingVersion() { modules.require(ModuleSwitchService.Module.SANMING); return ApiResponse.ok(meta.sanmingVersion()); }

    @GetMapping("/meihua/version")
    public ApiResponse<Meihua.Version> meihuaVersion() { modules.require(ModuleSwitchService.Module.MEIHUA); return ApiResponse.ok(meta.meihuaVersion()); }

    @GetMapping("/meihua/topics")
    public ApiResponse<List<Meihua.TopicInfo>> meihuaTopics() { modules.require(ModuleSwitchService.Module.MEIHUA); return ApiResponse.ok(meta.meihuaTopics()); }

    @GetMapping("/meihua/trigrams")
    public ApiResponse<List<Meihua.TrigramInfo>> meihuaTrigrams() { modules.require(ModuleSwitchService.Module.MEIHUA); return ApiResponse.ok(meta.meihuaTrigrams()); }

    @GetMapping("/liuyao/version")
    public ApiResponse<Liuyao.Version> liuyaoVersion() { modules.require(ModuleSwitchService.Module.LIUYAO); return ApiResponse.ok(meta.liuyaoVersion()); }

    @GetMapping("/liuyao/topics")
    public ApiResponse<List<Liuyao.TopicInfo>> liuyaoTopics() { modules.require(ModuleSwitchService.Module.LIUYAO); return ApiResponse.ok(meta.liuyaoTopics()); }

    @GetMapping("/liuyao/reference")
    public ApiResponse<Liuyao.Reference> liuyaoReference() { modules.require(ModuleSwitchService.Module.LIUYAO); return ApiResponse.ok(meta.liuyaoReference()); }

    @GetMapping("/tiao-hou/version")
    public ApiResponse<Responses.RuleVersion> tiaoHouVersion() { modules.require(ModuleSwitchService.Module.QIONGTONG); return ApiResponse.ok(meta.tiaoHouVersion()); }
}
