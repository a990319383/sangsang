package com.sangsang.config.properties;

import com.sangsang.domain.constants.NumberConstant;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;


/**
 * @author liutangqi
 * @date 2025/5/26 11:28
 */
@Data
@ConfigurationProperties(prefix = "sangsang")
public class SangSangProperties {
    /**
     * 扫描的实体类的包路径
     * 如需使用涉及到往实体类上标注注解的功能，就需要配置扫描路径
     */
    private List<String> scanEntityPackage = new ArrayList<>();
    /**
     * sql语法解析的LRU缓存长度
     * 默认500
     */
    private Integer lruCapacity = NumberConstant.FIVE_HUNDRED;

    /**
     * 是否自动补齐当前库的表结构信息到本地缓存，只会缓存需要用到的表结构
     * 默认值是补齐，若遇数据库没权限则关闭此配置项
     * 如果项目是mybatis项目，本身没有实体类的话，开启此配置，实体类只保留需要标注的字段即可
     */
    private boolean autoFill = true;

    /**
     * 是否区分大小写敏感
     * 默认是大小写不敏感
     */
    private boolean caseSensitive = false;

    /**
     * 数据库标识符的引用符，比如mysql是 ` 达梦数据库是 "
     * 默认不配置的话，会从当前Spring容器中的dataSource中获取
     * 当使用语法转换功能时，项目中可能同时出现两个数据库的标识符引用符，所以这里是List
     * 一般不用单独配置此项，只有自己扩展了新的异构数据库的语法转换时，项目中同时出现了转换前和转换后的数据库的不同标识符引用符，才用单独配置
     */
    private List<String> identifierQuote = new ArrayList<>();

    /**
     * 当框架语法解析遇到异常时，是否抛出异常，不再继续往下执行
     * 默认是true: 抛出异常，中断往下执行，避免执行错误的sql，导致数据异常
     */
    private boolean failClosed = true;

    /**
     * 加解密相关的配置
     **/
    private EncryptorProperties encryptor;
    /**
     * 脱敏相关的配置
     **/
    private DesensitizeProperties desensitize;
    /**
     * sql语法转换相关的配置
     */
    private TransformationProperties transformation;

    /**
     * 数据权限隔离的相关配置
     **/
    private IsolationProperties isolation;

    /**
     * 字段设置默认值相关配置
     */
    private FieldDefaultProperties fieldDefault;
}
