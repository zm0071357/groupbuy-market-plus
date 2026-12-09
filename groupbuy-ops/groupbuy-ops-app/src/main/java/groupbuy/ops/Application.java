package groupbuy.ops;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** 内部运营服务启动及持久化适配装配。 */
@SpringBootApplication
@MapperScan({"groupbuy.ops.infrastructure.dao", "groupbuy.merchant.infrastructure.dao"})
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

}
