package com.campusmarket.m13block.service;

import com.campusmarket.m01auth.service.*;
import com.campusmarket.m13block.repository.BlockRepository;
import com.campusmarket.m13block.repository.BlockRepository.BlockedUser;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Internal boundary for M04, recommendations and matching. Writers lock both user rows first. */
@Service
public class BlockService {
    private final CurrentUserService current;
    private final UserDirectoryService users;
    private final BlockRepository blocks;
    public BlockService(CurrentUserService current,UserDirectoryService users,BlockRepository blocks) {
        this.current=current; this.users=users; this.blocks=blocks;
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void block(long target) {
        long actor=current.requireCurrentUserId(); validate(actor,target);
        users.lockAll(List.of(actor,target)); current.requireCurrentUserId();
        if(!blocks.outgoing(actor,target)) blocks.add(actor,target);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void unblock(long target) {
        long actor=current.requireCurrentUserId(); validate(actor,target);
        users.lockAll(List.of(actor,target)); current.requireCurrentUserId();
        blocks.remove(actor,target);
    }
    @Transactional(readOnly=true)
    public List<BlockedUser> myBlocks() { return blocks.list(current.requireCurrentUserId()); }
    public boolean isEitherBlocked(long first,long second) { return blocks.either(first,second); }
    public boolean hasBlocked(long actor,long target) { return blocks.outgoing(actor,target); }
    public Set<Long> blockedRelations(long actor,Collection<Long> targets) { return blocks.related(actor,targets,true); }
    public Set<Long> activelyBlocked(long actor,Collection<Long> targets) { return blocks.related(actor,targets,false); }
    private void validate(long actor,long target) {
        if(target<=0) throw M01Exception.invalid("用户 ID 必须为正整数");
        if(actor==target) throw M01Exception.invalid("不能拉黑自己");
    }
}
