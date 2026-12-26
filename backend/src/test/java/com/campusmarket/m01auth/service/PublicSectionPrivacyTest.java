package com.campusmarket.m01auth.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PublicSectionPrivacyTest {
    @Test void reviewImagesAreAnExplicitBoundedLocalUrlAllowlist() {
        var service=new ProfileService(null,null,null,null,null,null,new ObjectMapper(),null);
        var input=new ProfileQueries.Section("AVAILABLE",List.of(Map.of("id",1,"email","private",
            "images",List.of("https://external.test/a.png","javascript:alert(1)","/uploads/../a.png",
                "/uploads/202612/a.png","/uploads/b.jpg","/uploads/c.jpeg","/uploads/d.png"))));
        var result=(Map<?,?>)service.safeSection(input,true).items().get(0);
        assertThat(result.get("images")).isEqualTo(List.of("/uploads/202612/a.png","/uploads/b.jpg","/uploads/c.jpeg"));
        assertThat(result.containsKey("email")).isFalse();
        var empty=new ProfileQueries.Section("AVAILABLE",List.of(Map.of("id",2)));
        assertThat(((Map<?,?>)service.safeSection(empty,true).items().get(0)).get("images")).isEqualTo(List.of());
    }
    @Test void untrustedAdaptersCannotExposePrivateFields() {
        var service=new ProfileService(null,null,null,null,null,null,new ObjectMapper(),null);
        var input=new ProfileQueries.Section("AVAILABLE",List.of(Map.of("id",1,"title","book","price",12,"email","private","orders","private","favorites","private","location","private")));
        var item=service.safeSection(input,false);
        assertThat(item.items()).hasSize(1);
        assertThat(item.items().get(0).toString()).contains("title=book").doesNotContain("email","orders","favorites","location","private");
        assertThat(service.safeSection(null,false).status()).isEqualTo("NOT_INTEGRATED");
    }

    @Test void reviewProjectionIncludesOnlySafePublicImagesAndFields() {
        var service=new ProfileService(null,null,null,null,null,null,new ObjectMapper(),null);
        var input=new ProfileQueries.Section("AVAILABLE",List.of(Map.of(
                "id",1,"rating","good","content","很好","images",
                List.of("/uploads/202612/example.png","https://example.org/private.png","/uploads/../secret.png"),
                "email","private","orderId",2)));
        var result=service.safeSection(input,true).items().get(0).toString();
        assertThat(result).contains("rating=good","/uploads/202612/example.png")
                .doesNotContain("email","orderId","example.org","secret");
    }
}
