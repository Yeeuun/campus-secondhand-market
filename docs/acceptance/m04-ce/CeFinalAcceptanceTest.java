package com.campusmarket.m08admin;

import com.campusmarket.m08admin.service.*;
import com.campusmarket.m04order.service.*;
import com.campusmarket.m04order.dto.CreateOrderRequest;
import com.campusmarket.m01auth.service.CurrentUserService;
import com.campusmarket.m05message.service.M05Exception;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"m04.order.enabled=true","d.scheduler.enabled=false",
 "spring.main.banner-mode=off","m04.order.auto-complete.initial-delay-ms=3600000",
 "spring.task.scheduling.enabled=false"})
class CeFinalAcceptanceTest {
 @Autowired JdbcTemplate db;
 @Autowired PlatformTransactionManager manager;
 @Autowired UserBanService bans;
 @Autowired OrderAdminService admin;
 @Autowired OrderApplicationService orders;
 ExecutorService pool=Executors.newFixedThreadPool(3);
 void actor(long id) { SecurityContextHolder.getContext().setAuthentication(
   new UsernamePasswordAuthenticationToken(new CurrentUserService.Principal(id),null,List.of())); }
 int n(String sql,Object... p) { return db.queryForObject(sql,Integer.class,p); }
 String s(String sql,Object... p) { return db.queryForObject(sql,String.class,p); }
 void eq(String expected,String sql,Object... p) { assertEquals(expected,s(sql,p)); }
 void count(int expected,String sql,Object... p) { assertEquals(expected,n(sql,p)); }
 @BeforeEach void seed() {
  assertEquals("campus_market_ce_final_test",s("SELECT DATABASE()"));
  assertEquals("8",s("SELECT SUBSTRING_INDEX(VERSION(),'.',1)"));
  for(String table:List.of("audit_log_detail","audit_log","message","trade_order","conversation","item_image","item","category","`user`"))
   db.update("DELETE FROM "+table);
  for(int id=1;id<=5;id++) db.update("INSERT INTO `user`(id,email,nickname,role,status,registered_at,updated_at) VALUES(?,?,?,?,?,NOW(6),NOW(6))",
    id,"ce-final-"+id+"@mail.szpu.edu.cn","fixture"+id,id==1?"admin":"user","active");
  db.update("INSERT INTO category(id,name,level,sort_order,enabled) VALUES(1,'CE fixture',1,0,TRUE)");
  actor(1);
 }
 void evidence(String text) {
  try { java.nio.file.Files.writeString(java.nio.file.Path.of("target/ce-final-evidence.jsonl"),
    new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(Map.of("event",text))+"\n",
    java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND); }
  catch(Exception e) { throw new IllegalStateException(e); }
 }
 @AfterEach void close(TestInfo info) {
  try {
   evidence(info.getDisplayName()+" orders="+db.queryForList("SELECT id,item_id,buyer_id,seller_id,status,cancel_by FROM trade_order ORDER BY id")
    +" items="+db.queryForList("SELECT id,status,off_shelf_source FROM item ORDER BY id")
    +" users="+db.queryForList("SELECT id,status,role FROM `user` ORDER BY id")
    +" notices="+db.queryForList("SELECT event_key,msg_type FROM message ORDER BY id")
    +" audit="+db.queryForList("SELECT actor_id,target_type,target_id,action FROM audit_log ORDER BY id")
    +" details="+n("SELECT COUNT(*) FROM audit_log_detail"));
  } finally { SecurityContextHolder.clearContext(); pool.shutdownNow(); }
 }
 void item(int id,int seller,String status) {
  db.update("INSERT INTO item(id,seller_id,category_id,title,price,`condition`,description,status,audit_status) VALUES(?,?,1,?,10,1,'fixture',?,'approved')",id,seller,"fixture"+id,status);
  db.update("INSERT INTO item_image(item_id,url,is_cover) VALUES(?,'/uploads/fixture.png',1)",id);
 }
 void convo(int item,int buyer,int seller) {
  db.update("INSERT INTO conversation(item_id,buyer_id,seller_id,item_title,created_at,last_message_at) VALUES(?,?,?,'fixture',NOW(6),NOW(6))",item,buyer,seller);
 }
 void order(int id,int item,int buyer,int seller,String status,boolean conversation) {
  db.update("INSERT INTO trade_order(id,item_id,item_title_snapshot,item_price_snapshot,item_cover_snapshot,buyer_id,seller_id,status,appoint_time,appoint_place,completed_at) VALUES(?,?,'fixture',10,'/uploads/fixture.png',?,?,?,DATE_ADD(NOW(),INTERVAL 1 DAY),'library',IF(?='completed',NOW(),NULL))",
   id,item,buyer,seller,status,status);
  if(conversation) convo(item,buyer,seller);
 }
 void state(int id,String status,String source) {
  eq(status,"SELECT status FROM trade_order WHERE id=?",id);
  if(source!=null) eq(source,"SELECT cancel_by FROM trade_order WHERE id=?",id);
 }
 void notices(int id,String type,int expected) {
  count(expected,"SELECT COUNT(*) FROM message WHERE event_key LIKE ?", "order:"+id+":"+type+":%");
 }
 void audit(int id,String action,int expected) {
  count(expected,"SELECT COUNT(*) FROM audit_log WHERE target_id=? AND action=?",id,action);
 }
 @Test void g1AdminCancel() {
  item(10,3,"sold"); order(100,10,2,3,"pending_trade",true);
  assertEquals("cancelled",admin.cancel(100,"test").status());
  state(100,"cancelled","admin"); eq("on_sale","SELECT status FROM item WHERE id=10");
  notices(100,"ADMIN_CANCELLED",2); audit(100,"ORDER_CANCELLED",1);
 }
 @Test void g2BuyerBan() {
  item(10,3,"on_sale"); order(100,10,2,3,"pending_confirm",true);
  item(11,4,"sold"); order(101,11,2,4,"pending_trade",true);
  bans.ban(2,"test"); state(100,"cancelled","system"); state(101,"cancelled","system");
  eq("banned","SELECT status FROM `user` WHERE id=2");
  eq("on_sale","SELECT status FROM item WHERE id=10"); eq("on_sale","SELECT status FROM item WHERE id=11");
  notices(100,"ACCOUNT_BANNED_CANCELLED",2); notices(101,"ACCOUNT_BANNED_CANCELLED",2);
  audit(2,"USER_BANNED",1); count(1,"SELECT COUNT(*) FROM audit_log_detail");
 }
 @Test void g3SellerBan() {
  item(10,3,"on_sale"); order(100,10,2,3,"pending_confirm",true);
  item(11,3,"sold"); order(101,11,4,3,"pending_trade",true);
  item(12,3,"sold"); order(102,12,5,3,"completed",true);
  bans.ban(3,"test"); state(100,"cancelled","system"); state(101,"cancelled","system"); state(102,"completed",null);
  eq("off_shelf","SELECT status FROM item WHERE id=10"); eq("off_shelf","SELECT status FROM item WHERE id=11");
  eq("sold","SELECT status FROM item WHERE id=12"); eq("banned","SELECT status FROM `user` WHERE id=3");
  notices(100,"ACCOUNT_BANNED_CANCELLED",2); notices(101,"ACCOUNT_BANNED_CANCELLED",2);
  notices(102,"ACCOUNT_BANNED_CANCELLED",0); audit(3,"USER_BANNED",1);
 }
 void await(CountDownLatch l) { try { if(!l.await(12,TimeUnit.SECONDS)) throw new IllegalStateException("latch timeout"); }
 catch(InterruptedException e) { throw new RuntimeException(e); } }
 void waitForLock() throws Exception {
  long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
  while(System.nanoTime()<end) {
   if(n("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA=DATABASE()")>0) {
    evidence("lock wait "+db.queryForList("SELECT l.OBJECT_NAME,l.INDEX_NAME,l.LOCK_MODE,l.LOCK_STATUS FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_SCHEMA=DATABASE()")); return;
   }
   Thread.sleep(25);
  }
  fail("No observed MySQL lock wait");
 }
 TransactionTemplate tx() { var t=new TransactionTemplate(manager); t.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED); t.setTimeout(20); return t; }
 <T> Future<T> run(long id,Callable<T> work) { return pool.submit(()->{actor(id); try{return work.call();}finally{SecurityContextHolder.clearContext();}}); }
 long create(int item) { return orders.create(new CreateOrderRequest((long)item,OrderBusinessClock.now().plusDays(1),"library")).orderId(); }
 @Test void g4CreateBarrierAndScopeRetry() throws Exception {
  item(10,3,"on_sale"); convo(10,2,3);
  var locked=new CountDownLatch(1); var release=new CountDownLatch(1);
  var ban=run(1,()->bans.banWithCompletion(2,"test",()->{locked.countDown();await(release);}));
  await(locked);
  var create=run(2,()->create(10));
  try {waitForLock();} finally {release.countDown();}
  ban.get(15,TimeUnit.SECONDS);
  assertThrows(ExecutionException.class,()->create.get(15,TimeUnit.SECONDS));
  count(0,"SELECT COUNT(*) FROM trade_order"); eq("banned","SELECT status FROM `user` WHERE id=2");
  db.update("UPDATE `user` SET status='active' WHERE id=2");
  order(100,10,2,3,"pending_confirm",false);
  item(11,4,"on_sale"); convo(11,2,4);
  var held=new CountDownLatch(1); var free=new CountDownLatch(1);
  var holder=run(1,()->tx().execute(st->{db.queryForObject("SELECT id FROM item WHERE id=10 FOR UPDATE",Long.class); held.countDown();await(free);return true;}));
  await(held);
  var retry=run(1,()->bans.ban(2,"scope"));
  try {waitForLock(); long id=run(2,()->create(11)).get(10,TimeUnit.SECONDS); assertTrue(id>0);}
  finally {free.countDown();}
  holder.get(15,TimeUnit.SECONDS);
  // The initial fixture has its own legal conversation.
  retry.get(15,TimeUnit.SECONDS);
  count(0,"SELECT COUNT(*) FROM trade_order WHERE buyer_id=2 AND status IN ('pending_confirm','pending_trade')");
  count(2,"SELECT COUNT(*) FROM trade_order WHERE buyer_id=2 AND status='cancelled' AND cancel_by='system'");
 }
 @Test void g5AcceptBan() throws Exception {
  item(10,3,"on_sale"); order(100,10,2,3,"pending_confirm",true);
  var accepted=new CountDownLatch(1); var release=new CountDownLatch(1);
  var accept=run(3,()->tx().execute(st->{var r=orders.accept(100);accepted.countDown();await(release);return r;}));
  await(accepted); var ban=run(1,()->bans.ban(2,"test"));
  try {waitForLock();} finally {release.countDown();}
  accept.get(15,TimeUnit.SECONDS); ban.get(15,TimeUnit.SECONDS);
  state(100,"cancelled","system"); eq("on_sale","SELECT status FROM item WHERE id=10");
  notices(100,"ORDER_ACCEPTED",1); notices(100,"ACCOUNT_BANNED_CANCELLED",2); audit(2,"USER_BANNED",1);
 }
 @Test void g6MissingConversation() {
  item(10,3,"sold"); order(100,10,2,3,"pending_trade",false);
  var e=assertThrows(M05Exception.class,()->bans.ban(2,"test"));
  assertEquals("CONVERSATION_REQUIRED",e.code());
  state(100,"pending_trade",null); eq("sold","SELECT status FROM item WHERE id=10");
  eq("active","SELECT status FROM `user` WHERE id=2");
  count(0,"SELECT COUNT(*) FROM conversation"); count(0,"SELECT COUNT(*) FROM message"); audit(2,"USER_BANNED",0);
 }
 @Test void g7AuditFailure() {
  item(10,3,"sold"); order(100,10,2,3,"pending_trade",true);
  assertEquals(1,n("SELECT COUNT(*) FROM information_schema.triggers WHERE trigger_schema=DATABASE() AND trigger_name='ce_final_audit_fail'"));
  try {
   assertThrows(RuntimeException.class,()->bans.ban(2,"ce-audit-failure"));
   state(100,"pending_trade",null); eq("sold","SELECT status FROM item WHERE id=10");
   eq("active","SELECT status FROM `user` WHERE id=2");
   count(0,"SELECT COUNT(*) FROM message"); count(0,"SELECT COUNT(*) FROM audit_log"); count(0,"SELECT COUNT(*) FROM audit_log_detail");
  } finally { /* Trigger is removed by the isolated database administrator. */ }
 }
}
