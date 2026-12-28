-- Optional local seed data. Run after the two schema files in a disposable database.
INSERT INTO `user` (id) VALUES (1), (2), (3);
INSERT INTO item (id, seller_id, status) VALUES (100, 1, 'on_sale');
