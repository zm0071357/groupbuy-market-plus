package groupbuy.ops.domain.account.ops.model.valobj;

/** 一个可授权的目录、菜单或操作。顶级节点的 parentCode 为空。 */
public record PermissionGrantVO(String code, String parentCode, String label, PermissionKindEnum kind, int sortOrder) {
}
