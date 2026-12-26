package groupbuy.market.plus.infrastructure.dao;

import groupbuy.market.plus.infrastructure.dao.po.WebhookKeyRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 仅访问开放平台商城的回调密钥列。 */
@Mapper
public interface WebhookKeyDao {
    /** 读取指定商城的密钥快照。 */
    WebhookKeyRow find(@Param("mallId") String mallId);

    /** 按版本保存待启用密文。 */
    int stage(@Param("mallId") String mallId, @Param("revision") int revision, @Param("sealed") String sealed);

    /** 按版本启用，旧密文不再使用。 */
    int activate(@Param("mallId") String mallId, @Param("revision") int revision);

    /** 操作者来自已校验的开发者会话。 */
    int audit(@Param("mallId") String mallId, @Param("revision") int revision,
              @Param("accountId") long accountId, @Param("operation") String operation);

    /** 按商城和操作版本读取时间，避免将其他商城配置修改时间当成密钥变更时间。 */
    java.time.Instant changedAt(@Param("mallId") String mallId, @Param("revision") int revision);
}
