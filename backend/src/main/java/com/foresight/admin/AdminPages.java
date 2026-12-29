package com.foresight.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.foresight.exception.ApiException;

import java.util.List;
import java.util.Locale;

/**
 * 新增后台列表的分页结构。后台前端按契约读取 list，同时保留 items 与既有后台接口（{ items, total, page, size }）一致。
 * page 从 0 开始。
 */
public final class AdminPages {
    private AdminPages() {}

    public record Page<T>(List<T> list, long total, int page, int size) {
        @JsonProperty("items")
        public List<T> items() { return list; }
    }

    public static int[] page(Integer page, Integer size) {
        int p = page == null ? 0 : page, s = size == null ? 20 : size;
        if (p < 0 || p > 100_000) throw ApiException.invalid("page", "page 须从0开始且不超过100000");
        return new int[]{p, Math.max(1, Math.min(100, s))};
    }

    public static String like(String keyword) {
        if (keyword == null || keyword.isBlank()) return null;
        String k = keyword.trim();
        if (k.length() > 64) throw ApiException.invalid("keyword", "搜索关键词不能超过64个字符");
        return "%" + k.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
