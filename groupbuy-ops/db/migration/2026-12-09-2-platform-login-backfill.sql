-- MySQL 8，先执行登录标识建表，并暂停运营与商家账号写入。切换及回滚后的补登可重复执行。
-- 商家原账号 ID、密码摘要、申请归属及邮箱字段保持兼容，仅补齐平台登录标识。
DROP PROCEDURE IF EXISTS backfill_platform_login_identity;

DELIMITER $$
CREATE PROCEDURE backfill_platform_login_identity()
BEGIN
    DECLARE migration_done BOOLEAN DEFAULT FALSE;
    DECLARE merchant_id BIGINT;
    DECLARE email_value VARCHAR(254);
    DECLARE merchant_role VARCHAR(32);
    DECLARE usable_email VARCHAR(254);
    DECLARE candidate VARCHAR(8);
    DECLARE attempt_count INT;
    DECLARE username_taken BOOLEAN;
    DECLARE pending_merchant CURSOR FOR
        SELECT a.id, LOWER(TRIM(a.email)), a.role
        FROM merchant_account a
        WHERE NOT EXISTS (
            SELECT 1 FROM platform_login_identity i WHERE i.account_type = 'MERCHANT' AND i.account_id = a.id
        )
        ORDER BY a.id;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET migration_done = TRUE;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    IF EXISTS (
        SELECT 1 FROM ops_user o
        INNER JOIN platform_login_identity i ON i.username = LOWER(TRIM(o.username))
        WHERE i.account_type <> 'OPERATOR' OR i.account_id <> o.id
    ) OR EXISTS (
        SELECT LOWER(TRIM(username)) FROM ops_user GROUP BY LOWER(TRIM(username)) HAVING COUNT(*) > 1
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '平台用户名冲突，请核实账号归属后重跑登录标识回填';
    END IF;

    INSERT INTO platform_login_identity (account_type, account_id, username)
    SELECT 'OPERATOR', o.id, LOWER(TRIM(o.username))
    FROM ops_user o
    WHERE NOT EXISTS (
        SELECT 1 FROM platform_login_identity i WHERE i.account_type = 'OPERATOR' AND i.account_id = o.id
    );

    OPEN pending_merchant;
    merchant_loop: LOOP
        FETCH pending_merchant INTO merchant_id, email_value, merchant_role;
        IF migration_done THEN
            LEAVE merchant_loop;
        END IF;
        SET usable_email = email_value;
        -- 旧注册流程已验证商城开发者的邮箱，发放账号及有冲突的邮箱需另行核实。
        IF merchant_role <> 'MALL_DEVELOPER'
           OR EXISTS (SELECT 1 FROM platform_login_identity WHERE verified_email = email_value)
           OR EXISTS (SELECT 1 FROM merchant_account WHERE id <> merchant_id AND LOWER(TRIM(email)) = email_value) THEN
            SET usable_email = NULL;
        END IF;

        SET attempt_count = 0;
        retry_username: LOOP
            SET attempt_count = attempt_count + 1;
            SET candidate = LPAD(MOD(CAST(CONV(HEX(RANDOM_BYTES(4)), 16, 10) AS UNSIGNED), 100000000), 8, '0');
            SET username_taken = FALSE;
            BEGIN
                DECLARE CONTINUE HANDLER FOR 1062 SET username_taken = TRUE;
                INSERT INTO platform_login_identity (account_type, account_id, username, verified_email)
                VALUES ('MERCHANT', merchant_id, candidate, usable_email);
            END;
            IF NOT username_taken THEN
                LEAVE retry_username;
            END IF;
            IF attempt_count >= 32 THEN
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '耗尽随机用户名重试次数，账号回填已回滚';
            END IF;
        END LOOP;
    END LOOP;
    CLOSE pending_merchant;

    COMMIT;
END$$
DELIMITER ;

CALL backfill_platform_login_identity();
DROP PROCEDURE backfill_platform_login_identity;

-- 切换前核对。未绑定邮箱的商家账号需按历史邮箱冲突流程人工核实。
SELECT account_type, COUNT(*) AS account_count,
       SUM(CASE WHEN verified_email IS NULL THEN 1 ELSE 0 END) AS accounts_without_verified_email
FROM platform_login_identity
GROUP BY account_type;
