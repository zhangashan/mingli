package com.foresight.service;

import com.foresight.exception.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

public final class Paging {
    private Paging() {}
    public static PageRequest of(Integer page, Integer size, Sort sort) {
        int p = page == null ? 1 : page;
        int s = size == null ? 20 : size;
        if (p < 1 || p > 100_000) throw ApiException.invalid("page", "page 须从1开始且不超过100000");
        if (s < 1 || s > 100) throw ApiException.invalid("size", "size 须在1–100之间");
        return PageRequest.of(p - 1, s, sort);
    }
}
