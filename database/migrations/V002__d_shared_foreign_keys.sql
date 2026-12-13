-- Apply only after verifying team physical names, signed BIGINT types and clean existing data.
-- Does not add FKs to the polymorphic report target_id.
ALTER TABLE review
 ADD CONSTRAINT fk_review_order FOREIGN KEY(order_id) REFERENCES trade_order(id),
 ADD CONSTRAINT fk_review_item FOREIGN KEY(item_id) REFERENCES item(id),
 ADD CONSTRAINT fk_review_from FOREIGN KEY(from_user_id) REFERENCES `user`(id),
 ADD CONSTRAINT fk_review_to FOREIGN KEY(to_user_id) REFERENCES `user`(id);
ALTER TABLE report
 ADD CONSTRAINT fk_report_author FOREIGN KEY(reporter_id) REFERENCES `user`(id),
 ADD CONSTRAINT fk_report_order FOREIGN KEY(order_id) REFERENCES trade_order(id);
ALTER TABLE report_guard
 ADD CONSTRAINT fk_report_guard_author FOREIGN KEY(reporter_id) REFERENCES `user`(id);
