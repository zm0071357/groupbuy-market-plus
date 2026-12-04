package groupbuy.market.plus.config;

import groupbuy.market.plus.domain.configuration.model.valobj.DccParameter;
import groupbuy.market.plus.infrastructure.dcc.RedisDccParameterRepository;
import groupbuy.market.plus.types.annotations.DCCValue;
import groupbuy.market.plus.types.common.Constants;
import groupbuy.market.plus.types.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.redisson.api.RBucket;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 动态配置中心
 */
@Slf4j
@Configuration
public class DCCValueBeanFactory implements BeanPostProcessor {
    private final RedissonClient redissonClient;
    private final Map<String, Object> dccObjectMap = new HashMap<>();

    public DCCValueBeanFactory(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    /**
     * 发布者
     */
    @Bean("dccTopicPublisher")
    public RTopic dccTopicPublisher(RedissonClient redissonClient) {
        return redissonClient.getTopic(RedisDccParameterRepository.TOPIC);
    }

    /**
     * 订阅者
     */
    @Bean("dccTopicSubscriber")
    public RTopic dccTopicSubscriber(RedissonClient redissonClient) {
        RTopic topic = redissonClient.getTopic(RedisDccParameterRepository.TOPIC);
        topic.addListener(String.class, (channel, message) -> applyMessage(message));
        return topic;
    }

    private synchronized void applyMessage(String message) {
        // 旧消息仍只按第一个逗号分隔，黑名单值可以包含逗号。
        String[] parts = message.split(Constants.SPLIT, 2);
        if (parts.length != 2) {
            log.warn("DCC 消息格式错误，已忽略");
            return;
        }

        String refreshPrefix = RedisDccParameterRepository.REFRESH_PREFIX;
        boolean refresh = parts[0].startsWith(refreshPrefix);
        String key = refresh ? parts[0].substring(refreshPrefix.length()) : parts[0];
        try {
            DccParameter parameter = DccParameter.forKey(key);
            RBucket<String> bucket = redissonClient.getBucket(RedisDccParameterRepository.REDIS_KEY_PREFIX + key);
            String rawValue = refresh ? bucket.get() : parts[1];
            if (rawValue == null) {
                return;
            }
            String value = parameter.normalize(rawValue);
            // 管理接口已经写入 Redis，刷新通知只能读取，迟到的刷新也会加载最新值。
            if (!refresh && bucket.isExists()) {
                bucket.set(value);
            }

            Object targetBean = dccObjectMap.get(key);
            if (targetBean != null) {
                Field field = targetBean.getClass().getDeclaredField(key);
                field.setAccessible(true);
                field.set(targetBean, value);
                field.setAccessible(false);
                log.info("DCC 实例刷新完成，参数：{}", key);
            }
        } catch (AppException exception) {
            log.warn("DCC 消息参数无效，已忽略");
        } catch (Exception exception) {
            log.error("DCC 配置刷新失败，异常类型：{}", exception.getClass().getSimpleName());
        }
    }

    @Override
    public synchronized Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        Class<?> targetBeanClass = bean.getClass();
        Object targetBeanObject = bean;

        if (AopUtils.isAopProxy(bean)) {
            targetBeanClass = AopUtils.getTargetClass(bean);
            targetBeanObject = AopProxyUtils.getSingletonTarget(bean);
        }

        Field[] fields = targetBeanClass.getDeclaredFields();
        for (Field field : fields) {
            if (!field.isAnnotationPresent(DCCValue.class)) continue;

            DCCValue dccValue = field.getAnnotation(DCCValue.class);
            String annotationValue = dccValue.value();
            if (StringUtils.isBlank(annotationValue)) {
                throw new RuntimeException(field.getName() + " @DCCValue 配置值不能为空");
            }

            // 使用冒号分割（与注解格式一致）
            String[] split = annotationValue.split(Constants.ENUMERATION_COMMA);
            String configKey = split[0];  // 配置键名，如 "downgradeSwitch"
            String defaultValue = split.length == 2 ? split[1] : null;
            String redisKey = RedisDccParameterRepository.REDIS_KEY_PREFIX + configKey;

            if (StringUtils.isBlank(defaultValue)) {
                throw new RuntimeException("DCC 配置错误：" + configKey + " 必须配置默认值");
            }

            try {
                RBucket<String> bucket = redissonClient.getBucket(redisKey);
                // 应用启动可能与运营写入并发，初始化只能创建缺失键。
                String actualValue = bucket.setIfAbsent(defaultValue)
                        ? defaultValue : Objects.requireNonNullElse(bucket.get(), defaultValue);
                field.setAccessible(true);
                field.set(targetBeanObject, actualValue);
                field.setAccessible(false);
                // 存储配置键名到 Bean 的映射
                dccObjectMap.put(configKey, targetBeanObject);
            } catch (Exception e) {
                throw new RuntimeException("DCC 配置初始化失败: " + configKey, e);
            }
        }
        return bean;
    }
}
