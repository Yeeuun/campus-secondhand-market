-- Disposable synthetic fixture data only. Never use this script against campus_market.
USE campus_market_ce_1214;
DELETE FROM message;
DELETE FROM conversation;
DELETE FROM trade_order;
DELETE FROM audit_log;
DELETE FROM favorite;
DELETE FROM item_image;
DELETE FROM item;
DELETE FROM email_verification_code;
DELETE FROM `user`;
DELETE FROM category;
