package com.foresight.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 原典引文。source（源文件名）与 volume（卷次）仅《三命通会》等多源典籍使用，其余典籍不输出。现代著作的 quote 对外为 null。 */
public record Citation(String book, String chapter, Integer lineStart, Integer lineEnd, String quote, String note,
                       @JsonInclude(JsonInclude.Include.NON_NULL) String source,
                       @JsonInclude(JsonInclude.Include.NON_NULL) String volume) {
    /** 兼容旧调用：无 source / volume。 */
    public Citation(String book, String chapter, Integer lineStart, Integer lineEnd, String quote, String note) {
        this(book, chapter, lineStart, lineEnd, quote, note, null, null);
    }
}
