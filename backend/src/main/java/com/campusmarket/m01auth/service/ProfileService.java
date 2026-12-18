package com.campusmarket.m01auth.service;

import com.campusmarket.common.ContentRiskPolicy;
import com.campusmarket.m01auth.dto.Profile;
import com.campusmarket.m01auth.dto.SelfProfile;
import com.campusmarket.m01auth.repository.AccountRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {
    public record PublicProfile(Profile user,ProfileQueries.Section onSale,ProfileQueries.Section sold,ProfileQueries.Section reviews) { }
    private final AccountRepository accounts;
    private final CurrentUserService current;
    private final AvatarService avatars;
    private final Clock clock;
    private final ObjectProvider<ProfileQueries.Items> items;
    private final ObjectProvider<ProfileQueries.Reviews> reviews;
    private final ObjectMapper mapper;
    private final ContentRiskPolicy contentRisk;
    public ProfileService(AccountRepository accounts,CurrentUserService current,AvatarService avatars,Clock clock,
            ObjectProvider<ProfileQueries.Items> items,ObjectProvider<ProfileQueries.Reviews> reviews,ObjectMapper mapper,
            ContentRiskPolicy contentRisk) {
        this.accounts=accounts; this.current=current; this.avatars=avatars; this.clock=clock; this.items=items; this.reviews=reviews; this.mapper=mapper; this.contentRisk=contentRisk;
    }
    public SelfProfile me() { return SelfProfile.from(current.requireCurrentUser()); }
    @Transactional
    public SelfProfile patch(Map<String,JsonNode> fields) {
        if(fields==null || fields.isEmpty() || !Set.of("nickname","avatarUrl","bio").containsAll(fields.keySet())) {
            throw M01Exception.invalid("仅允许修改 nickname、avatarUrl 和 bio，且至少提供一项");
        }
        long id=current.requireCurrentUserId();
        var account=accounts.lock(id).orElseThrow();
        if(!"active".equals(account.status())) throw new M01Exception(403,"ACCOUNT_BANNED","账号已被封禁");
        String nickname=account.nickname(), avatar=account.avatarUrl(), bio=account.bio();
        if(fields.containsKey("nickname")) {
            JsonNode node=fields.get("nickname");
            if(node==null || !node.isTextual()) throw M01Exception.invalid("昵称必须为字符串");
            nickname=node.textValue().trim();
            if(nickname.isBlank() || nickname.codePointCount(0,nickname.length())>64 || nickname.codePoints().anyMatch(Character::isISOControl)) {
                throw M01Exception.invalid("昵称须为 1 到 64 个字符且不含控制字符");
            }
        }
        if(fields.containsKey("avatarUrl")) {
            JsonNode node=fields.get("avatarUrl");
            if(node!=null && !node.isNull() && !node.isTextual()) throw M01Exception.invalid("头像路径必须为字符串或 null");
            avatar=node==null || node.isNull()?null:node.textValue();
            avatars.requireOwned(id,avatar);
        }
        if(fields.containsKey("bio")) {
            JsonNode node=fields.get("bio");
            if(node!=null && !node.isNull() && !node.isTextual()) throw M01Exception.invalid("简介必须为字符串或 null");
            bio=node==null || node.isNull()?null:node.textValue();
            if(bio!=null && bio.codePointCount(0,bio.length())>100) throw M01Exception.invalid("简介不能超过 100 个字符");
            if(bio!=null && bio.isEmpty()) bio=null;
            if(bio!=null && contentRisk.assess(bio).hardBlocked()) throw M01Exception.invalid("个人简介不能包含手机号、外部链接或违规内容");
        }
        accounts.updateProfile(id,nickname,avatar,bio,clock.instant());
        return SelfProfile.from(accounts.find(id).orElseThrow());
    }
    public PublicProfile profile(long id) {
        current.requireCurrentUser();
        if(id<=0) throw M01Exception.invalid("用户 ID 不合法");
        var user=accounts.find(id).orElseThrow(() -> new M01Exception(404,"USER_NOT_FOUND","用户不存在"));
        var itemAdapter=items.getIfAvailable(); var reviewAdapter=reviews.getIfAvailable();
        return new PublicProfile(Profile.from(user),itemAdapter==null?ProfileQueries.Section.disconnected():safeSection(itemAdapter.findOnSale(id),false),
                itemAdapter==null?ProfileQueries.Section.disconnected():safeSection(itemAdapter.findSold(id),false),
                reviewAdapter==null?ProfileQueries.Section.disconnected():safeSection(reviewAdapter.findReceived(id),true));
    }
    /** Explicit scalar allowlist prevents adapters accidentally exposing private records. */
    ProfileQueries.Section safeSection(ProfileQueries.Section section,boolean review) {
        if(section==null || !"AVAILABLE".equals(section.status()) || section.items()==null) return ProfileQueries.Section.disconnected();
        Set<String> allowed=review?Set.of("id","content","rating","createdAt","reviewerNickname"):Set.of("id","title","price","thumbnailUrl","status");
        var safe=section.items().stream().limit(50).map(item->{
            JsonNode node=mapper.valueToTree(item); var result=new LinkedHashMap<String,Object>();
            for(String key:allowed) { JsonNode field=node.path(key); if(field.isValueNode() && !field.isNull()) result.put(key,mapper.convertValue(field,Object.class)); }
            if (review) {
                var images = new java.util.ArrayList<String>();
                if (node.path("images").isArray()) for (JsonNode image : node.path("images")) {
                    if (image.isTextual() && image.textValue().matches("/uploads/(\\d{6}/)?[A-Za-z0-9_-]+\\.(jpg|jpeg|png)") && images.size()<3)
                        images.add(image.textValue());
                }
                result.put("images",java.util.List.copyOf(images));
            }
            return result;
        }).toList();
        return new ProfileQueries.Section("AVAILABLE",safe);
    }
}
