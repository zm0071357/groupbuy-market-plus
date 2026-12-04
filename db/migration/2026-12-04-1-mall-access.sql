-- 凭证仅存 SHA-256 十六进制摘要。商城 ID 由接入登记确定，使用精确字符比较。
CREATE TABLE group_buy_mall (
    mall_id VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    name VARCHAR(100) NOT NULL,
    enabled TINYINT(1) NOT NULL,
    callback_url VARCHAR(2048) NOT NULL,
    credential_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (mall_id),
    UNIQUE KEY uk_group_buy_mall_credential_hash (credential_hash)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
