package com.foresight.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 八字合盘的请求与响应。 */
public final class Hepan {
    private Hepan() {}

    public record Request(@NotNull(message = "请提供甲方信息") @Valid PartyInput partyA,
                          @NotNull(message = "请提供乙方信息") @Valid PartyInput partyB) {}

    /** profileId 与 birth 二选一，同时传时以 birth 为准。 */
    public record PartyInput(Long profileId, @Valid BirthInput birth, @Valid ChartOptions options) {}

    public record Result(String ruleSetVersion, Party partyA, Party partyB, List<Section> sections, List<String> notices) {}

    public record Party(String side, String label, Long profileId, String profileName, Chart chart) {}

    public record Section(String key, String title, String intro, List<Item> items, String emptyText) {}

    /**
     * 一条对照。sourced=false 时只有事实，conclusion、plainText 为 null，ruleIds、citations 为空。
     */
    public record Item(String type, String title, List<String> facts, List<Link> links, boolean sourced,
                       String conclusion, String plainText, List<String> ruleIds, List<Citation> citations, String note) {}

    /** 两盘之间的一处干支关系。 */
    public record Link(String type, List<Member> members) {}

    public record Member(String side, String position, String value) {}
}
