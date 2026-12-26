#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mode=${1:-offline}
case "$mode" in
  offline) ;;
  test-notify)
    : "${GROUPBUY_MALL_ID:?请设置独立测试商城编号}"
    : "${GROUPBUY_WEBHOOK_KEY:?请配置测试接收端验签密钥}"
    ;;
  integration)
    if [[ ${GROUPBUY_CONFIRM_ISOLATED:-} != YES ]]; then
      echo "请先确认使用专用隔离商城。此模式会在目标平台创建测试订单并模拟付款。" >&2
      exit 2
    fi
    for name in GROUPBUY_MALL_ID GROUPBUY_PLATFORM_URL GROUPBUY_API_KEY GROUPBUY_PUBLIC_BASE_URL GROUPBUY_WEBHOOK_KEY \
                MALL_SHOP_AUTH_TOKEN MALL_SHOP_PROFILE_TOKEN MALL_SKU_SEARCH_TOKEN MALL_SKU_VERIFY_TOKEN; do
      if [[ -z ${!name:-} ]]; then echo "缺少联调参数 $name" >&2; exit 2; fi
    done
    ;;
  *) echo "用法：bash scripts/run-scenarios.sh offline、test-notify 或 integration" >&2; exit 2 ;;
esac
jar=groupbuy-sdk-example/target/groupbuy-sdk-example-1.0.0-RC2.jar
if [[ ! -f "$jar" ]]; then echo "请在 groupbuy-sdk-java 执行 mvn clean package" >&2; exit 2; fi
exec java -jar "$jar" --spring.profiles.active="$mode"
