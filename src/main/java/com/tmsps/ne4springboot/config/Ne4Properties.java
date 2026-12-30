package com.tmsps.ne4springboot.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ne4 框架配置属性（前缀 {@code ne4}）。
 * <p>
 * 各属性展示的是默认生效值；实际读取优先级为 Spring {@code Environment}（含 application.yml）
 * &gt; 系统属性 &gt; 环境变量 &gt; 默认值。未在 {@code Environment} 中显式配置的键会清除静态覆盖，
 * 回退到系统属性/环境变量/默认值。
 */
@ConfigurationProperties(prefix = "ne4")
public class Ne4Properties {

	private Orm orm = new Orm();
	private Sql sql = new Sql();
	private Security security = new Security();
	private Web web = new Web();

	public Orm getOrm() {
		return orm;
	}

	public void setOrm(Orm orm) {
		this.orm = orm;
	}

	public Sql getSql() {
		return sql;
	}

	public void setSql(Sql sql) {
		this.sql = sql;
	}

	public Security getSecurity() {
		return security;
	}

	public void setSecurity(Security security) {
		this.security = security;
	}

	public Web getWeb() {
		return web;
	}

	public void setWeb(Web web) {
		this.web = web;
	}

	public static class Orm {
		private Boolean strictMapping = Boolean.TRUE;
		private Boolean inheritedFields = Boolean.TRUE;
		private Boolean strictArguments = Boolean.TRUE;
		private Boolean safePaging = Boolean.FALSE;
		private Integer maxPageSize = 1000;
		private Integer batchSize = 500;
		private Boolean optimisticLockEnabled = Boolean.FALSE;
		private Boolean logicalDeleteEnabled = Boolean.FALSE;
		private Boolean uniquenessEnabled = Boolean.FALSE;

		public Boolean getStrictMapping() {
			return strictMapping;
		}

		public void setStrictMapping(Boolean strictMapping) {
			this.strictMapping = strictMapping;
		}

		public Boolean getInheritedFields() {
			return inheritedFields;
		}

		public void setInheritedFields(Boolean inheritedFields) {
			this.inheritedFields = inheritedFields;
		}

		public Boolean getStrictArguments() {
			return strictArguments;
		}

		public void setStrictArguments(Boolean strictArguments) {
			this.strictArguments = strictArguments;
		}

		public Boolean getSafePaging() {
			return safePaging;
		}

		public void setSafePaging(Boolean safePaging) {
			this.safePaging = safePaging;
		}

		public Integer getMaxPageSize() {
			return maxPageSize;
		}

		public void setMaxPageSize(Integer maxPageSize) {
			this.maxPageSize = maxPageSize;
		}

		public Integer getBatchSize() {
			return batchSize;
		}

		public void setBatchSize(Integer batchSize) {
			this.batchSize = batchSize;
		}

		public Boolean getOptimisticLockEnabled() {
			return optimisticLockEnabled;
		}

		public void setOptimisticLockEnabled(Boolean optimisticLockEnabled) {
			this.optimisticLockEnabled = optimisticLockEnabled;
		}

		public Boolean getLogicalDeleteEnabled() {
			return logicalDeleteEnabled;
		}

		public void setLogicalDeleteEnabled(Boolean logicalDeleteEnabled) {
			this.logicalDeleteEnabled = logicalDeleteEnabled;
		}

		public Boolean getUniquenessEnabled() {
			return uniquenessEnabled;
		}

		public void setUniquenessEnabled(Boolean uniquenessEnabled) {
			this.uniquenessEnabled = uniquenessEnabled;
		}
	}

	public static class Security {
		private Boolean permissionsEnabled = Boolean.FALSE;

		public Boolean getPermissionsEnabled() {
			return permissionsEnabled;
		}

		public void setPermissionsEnabled(Boolean permissionsEnabled) {
			this.permissionsEnabled = permissionsEnabled;
		}
	}

	public static class Web {
		private Boolean tokenCheckEnabled = Boolean.FALSE;

		public Boolean getTokenCheckEnabled() {
			return tokenCheckEnabled;
		}

		public void setTokenCheckEnabled(Boolean tokenCheckEnabled) {
			this.tokenCheckEnabled = tokenCheckEnabled;
		}
	}

	public static class Sql {
		private Boolean logParameterValues = Boolean.FALSE;

		public Boolean getLogParameterValues() {
			return logParameterValues;
		}

		public void setLogParameterValues(Boolean logParameterValues) {
			this.logParameterValues = logParameterValues;
		}
	}
}
