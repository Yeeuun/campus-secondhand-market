-- Local development only. Replace the empty string with your own test email.
-- Run separately from check_zc_admin.sql. Existing accounts stay unchanged.
SET @test_email = '';

INSERT INTO campus_market.`user`
    (email, nickname, role, status, registered_at, updated_at)
SELECT @test_email, 'E联调管理员', 'admin', 'active', NOW(6), NOW(6)
FROM (SELECT 1) AS seed
LEFT JOIN campus_market.`user` AS existing ON LOWER(existing.email) = LOWER(@test_email)
WHERE REGEXP_LIKE(@test_email, '^[A-Za-z0-9_-]+@mail[.]szpu[.]edu[.]cn$', 'c')
  AND existing.id IS NULL;

SELECT ROW_COUNT() AS inserted_rows;
SELECT id, role, status FROM campus_market.`user` WHERE email = @test_email;
