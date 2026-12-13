package com.campusmarket.integration;

import com.campusmarket.m06review.dto.ReviewInput;
import com.campusmarket.m07report.dto.ReportInput;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InputContractTest {
    @Test void extraIdentityFieldsAreRejectedEvenIfHostIgnoresUnknownJson() {
        var mapper=new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class,()->mapper.readValue("{\"orderId\":100,\"level\":\"good\",\"fromUserId\":2}",ReviewInput.class));
        assertThrows(com.fasterxml.jackson.core.JsonProcessingException.class,()->mapper.readValue("{\"targetType\":\"item\",\"targetId\":10,\"reason\":\"other\",\"reporterId\":2}",ReportInput.class));
    }
}
