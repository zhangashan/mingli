package com.foresight.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class JsonCodec {
    private final ObjectMapper om;
    public JsonCodec(ObjectMapper om) { this.om = om; }
    public String write(Object o) {
        try { return om.writeValueAsString(o); } catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
    public <T> T read(String s, Class<T> type) {
        try { return om.readValue(s, type); } catch (JsonProcessingException e) { throw new IllegalStateException(e); }
    }
}
