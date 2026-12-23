package groupbuy.market.plus.domain.tag.adapter.repository;

public interface TagRepository {

    /**
     * 判断用户是否在人群标签范围内
     * @param tagId 人群标签ID
     * @param userId 用户ID
     * @return
     */
    boolean isTagCrowdUser(String tagId, String userId);

    /**
     * 人群标签的 Bitmap 是否存在
     * @param tagId 标签ID
     * @return
     */
    boolean isTagCrowdExists(String tagId);
}
