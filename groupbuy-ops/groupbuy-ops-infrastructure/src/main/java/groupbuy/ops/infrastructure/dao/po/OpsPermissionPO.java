package groupbuy.ops.infrastructure.dao.po;

/** 权限目录数据行，权限类型按库中的字符串保存。 */
public record OpsPermissionPO(String code, String parentCode, String label, String permissionKind, int sortOrder) {
}
