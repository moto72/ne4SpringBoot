package com.tmsps.ne4springboot.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.tmsps.ne4springboot.base.BaseMySQLService;
import com.tmsps.ne4springboot.base.IBaseService;
import com.tmsps.ne4springboot.orm.OrmMappingSupport;
import com.tmsps.ne4springboot.orm.SqlLogger;
import com.tmsps.ne4springboot.security.PermissionResolver;
import com.tmsps.ne4springboot.security.PermissionsAspect;
import com.tmsps.ne4springboot.security.TokenCheckAspect;
import com.tmsps.ne4springboot.security.TokenStore;
import com.tmsps.ne4springboot.storage.LocalStorageService;
import com.tmsps.ne4springboot.storage.StorageService;
import com.tmsps.ne4springboot.util.UploadUtil;

/**
 * Ne4 自动配置：从 Spring {@link Environment} 读取 {@code ne4.*} 开关并注入静态读取入口，
 * 保证未构造 {@code BaseMySQLService}（只用静态工具类或自定义 {@code IBaseService} 实现）时
 * {@code application.yml} 中的开关同样生效。
 * <p>
 * 未配置的键会清除静态覆盖，回退到系统属性/环境变量/默认值；默认注册 {@link StorageService}
 * （可用 {@code @ConditionalOnMissingBean} 被业务自定义 Bean 覆盖）并将其注册为 {@code UploadUtil} 的默认实现。
 * <p>
 * 同时默认注册 {@link IBaseService}（{@link BaseMySQLService}）：只要容器中存在 {@link JdbcTemplate}
 * 与 {@link NamedParameterJdbcTemplate}，业务工程无需 {@code @ComponentScan("com.tmsps.ne4springboot")}
 * 即可注入；过渡期保留 {@code BaseMySQLService} 的 {@code @Service}，自动配置使用
 * {@code @ConditionalOnMissingBean(IBaseService.class)} 避免与组件扫描重复注册，业务提供自定义
 * {@code IBaseService} 时以业务 Bean 为准。
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration")
@EnableConfigurationProperties({ Ne4Properties.class, Ne4UploadProperties.class })
public class Ne4AutoConfiguration {

	public Ne4AutoConfiguration(Environment environment) {
		OrmMappingSupport.configure(environment);
		SqlLogger.configure(environment);
	}

	/**
	 * 自动注册默认的 {@link IBaseService} 实现（过渡期保留 {@code BaseMySQLService} 的 {@code @Service}）。
	 * 仅在存在 JDBC 模板且业务未提供 {@link IBaseService} Bean 时生效。
	 */
	@Bean
	@ConditionalOnClass(JdbcTemplate.class)
	@ConditionalOnBean({ JdbcTemplate.class, NamedParameterJdbcTemplate.class })
	@ConditionalOnMissingBean(IBaseService.class)
	public BaseMySQLService baseMySQLService(JdbcTemplate jdbcTemplate,
			NamedParameterJdbcTemplate namedParameterJdbcTemplate, Environment environment) {
		return new BaseMySQLService(jdbcTemplate, namedParameterJdbcTemplate, environment);
	}

	/**
	 * 默认本地上传存储实现；业务可提供自己的 {@link StorageService} Bean 覆盖。
	 */
	@Bean
	@ConditionalOnMissingBean(StorageService.class)
	public StorageService storageService(Ne4UploadProperties uploadProperties) {
		return new LocalStorageService(uploadProperties);
	}

	/**
	 * 保留无参 {@code storageService()} 方法签名仅为保持二进制兼容（旧描述符
	 * {@code ()Lcom/tmsps/ne4springboot/storage/StorageService;}）。
	 * <p>
	 * 本方法<strong>刻意不标注 {@code @Bean}</strong>：Bean 注册由带参
	 * {@link #storageService(Ne4UploadProperties)} 完成，避免产生重复 Bean 定义。
	 * 业务新代码应使用带参 {@code @Bean} 方法或直接提供自定义 {@link StorageService} Bean，
	 * 不要依赖本兼容方法。
	 *
	 * @return 使用默认上传配置创建的 {@link StorageService}
	 */
	public StorageService storageService() {
		return storageService(new Ne4UploadProperties());
	}

	/**
	 * 容器启动完成后把生效的 {@link StorageService} 注册到静态工具入口；未启用自动配置时
	 * {@code UploadUtil} 继续使用内置默认实现，行为不变。
	 */
	@Bean
	public SmartInitializingSingleton ne4StorageServiceRegistrar(ObjectProvider<StorageService> storageServices) {
		return () -> storageServices.ifAvailable(UploadUtil::setStorageService);
	}

	/**
	 * 开启 @Permissions 校验时注册权限切面（关闭时不注册，保持行为不变）。
	 */
	@Bean
	@ConditionalOnProperty(prefix = "ne4.security", name = "permissions-enabled", havingValue = "true")
	public PermissionsAspect permissionsAspect(ObjectProvider<PermissionResolver> resolverProvider) {
		return new PermissionsAspect(resolverProvider);
	}

	/**
	 * 开启 @NeTokenCheck 时注册防重复提交切面（关闭时不注册，保持行为不变）。
	 */
	@Bean
	@ConditionalOnProperty(prefix = "ne4.web", name = "token-check-enabled", havingValue = "true")
	public TokenCheckAspect tokenCheckAspect(ObjectProvider<TokenStore> tokenStoreProvider) {
		return new TokenCheckAspect(tokenStoreProvider);
	}

	/**
	 * 注解类开关开启时必须提供对应的 SPI Bean，否则启动失败（fail-fast），不静默放行。
	 */
	@Bean
	public SmartInitializingSingleton ne4SecurityAnnotationCheck(ObjectProvider<PermissionResolver> resolvers,
			ObjectProvider<TokenStore> tokenStores) {
		return () -> {
			if (OrmMappingSupport.isPermissionsEnabled() && resolvers.getIfAvailable() == null) {
				throw new IllegalStateException(
						"ne4.security.permissions-enabled=true 但未提供 PermissionResolver Bean");
			}
			if (OrmMappingSupport.isTokenCheckEnabled() && tokenStores.getIfAvailable() == null) {
				throw new IllegalStateException("ne4.web.token-check-enabled=true 但未提供 TokenStore Bean");
			}
		};
	}
}
