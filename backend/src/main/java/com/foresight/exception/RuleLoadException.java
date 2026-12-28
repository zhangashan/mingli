package com.foresight.exception;

public class RuleLoadException extends ApiException {
    public RuleLoadException(String message) { super(ErrorCode.RULE_LOAD, message); }
}
