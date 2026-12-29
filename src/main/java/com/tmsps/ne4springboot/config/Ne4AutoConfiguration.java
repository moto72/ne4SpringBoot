package com.tmsps.ne4springboot.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.env.Environment;

import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.SqlLogger;

/**
 * Ne4 自动配置：从 Spring {@link Environment} 读取 {@code ne4.*} 开关并注入静态读取入口，
 * 保证未构造 {@code BaseMySQLService}（只用静态工具类或自定义 {@code IBaseService} 实现）时
 * {@code application.yml} 中的开关同样生效。
 * <p>
 * 未配置的键会清除静态覆盖，回退到系统属性/环境变量/默认值；不注册任何会改变既有 Bean 装配的组件。
 */
@AutoConfiguration
@EnableConfigurationProperties(Ne4Properties.class)
public class Ne4AutoConfiguration {

	public Ne4AutoConfiguration(Environment environment) {
		OrmMappingSupport.configure(environment);
		SqlLogger.configure(environment);
	}
}
