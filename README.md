# 【sangsang】

## 一个对业务代码零侵入的透明数据治理框架

[![Version](https://img.shields.io/badge/version-3.7.0--alpha-blue)](https://gitee.com/tired-of-the-water/sangsang)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![Java](https://img.shields.io/badge/Java-1.8%2B-orange)](https://www.oracle.com/java/)

> **旨在打造一个对业务代码零侵入的透明中间层**
>
> 基于 MyBatis 拦截器，通过动态 SQL 解析引擎
>
> 0侵入解决某些业务场景，**一处标注，全局生效**
>
> 区别于常规的解决方案，告别满项目标注

---

## 核心特性

| 特性 | 描述                 | 简介                                        | 长期维护 |
| :--- | :------------------- | ------------------------------------------- | :------- |
| 🔐    | 字段加解密           | 敏感字段自动插入加密，查询解密              | ✅        |
| 🔄    | 异构数据库语法转换   | 不同数据库的语法自动切换，如mysql自动转达梦 | ✅        |
| 🛡️    | 数据权限隔离         | sql查询时自动拼接上当前数据隔离的where条件  | ✅        |
| 📝    | 数据变更字段自动填充 | 数据发生变更，自动维护本条数据的某些字段值  | ✅        |
| 🎭    | 数据库字段查询脱敏   | sql查询获取到的字段自动脱敏                 | ❌        |

------

## 核心优势

- **零侵入** - 基于注解配置，无需修改业务代码。所有controller，service，mapper，入参响应层都不需要改动
- **全局生效** - **一处标注，全项目应用**。告别常规的满项目注解标注
- **灵活扩展** - 支持自定义策略和算法
- **性能优化** - LRU 缓存解析结果

------

## 版本说明

> 请使用最新版本，BUG 修复均在最新版本中

|      项目      | 说明            |
|:------------:|:--------------|
| 已发布最新版本git分支 | `master`      |
|    当前迭代版本git分支    | `3.7.0`       |
|   中央仓库最新版本   | `3.7.0-alpha` |

## 功能详解

> 各个功能的详细文件在/doc/capacity 下，点击下方链接快速跳转

[字段加解密](./doc/capacity/字段加解密.md)

[异构数据库语法转换](./doc/capacity/异构数据库语法转换.md)

[数据权限隔离](./doc/capacity/数据权限隔离.md)

[数据变更字段自动填充](./doc/capacity/数据变更字段自动填充.md)

[数据库字段查询脱敏](./doc/capacity/数据库字段查询脱敏.md)

## 演示平台

> 操作增删改查可以在界面看框架改写前后的sql，对项目有个直观感受，启动sangsang-demo子模块

>  db模式加解密功能演示平台
>
>  - http://www.sangsang.bond/db/
>
>  pojo模式加解密功能演示平台
>
>  - http://www.sangsang.bond/pojo/
>
>  数据权限自动隔离演示平台
>
>  - http://www.sangsang.bond/isolation/
>
>  异构数据库语法转换
>
>  - http://www.sangsang.bond/transformation/
>
>  数据变更字段自动填充演示平台
>
>  - http://www.sangsang.bond/fielddefault/

## 调试指南

> pull完代码，这里有详细的测试用例阅读指引，方便深入了解项目
>
> 详见《调试指南.md》

[调试指南](./doc/调试指南.md)

## 版本迭代记录

> 详细记录各版本修复的问题和新增的特性
>
> 详见《版本迭代记录.md》

[版本迭代记录](./doc/版本迭代记录.md)

## 技术支持

>  💡 意见和 BUG 欢迎群内讨论
>
> 对您有帮助的话，点个 **Star** ⭐ 是对我最大的肯定
>
> 💡 感恩每一颗小星星

|                             方式                             | 说明                                |
| :----------------------------------------------------------: |:----------------------------------|
| <img src="https://img.shields.io/badge/📧-邮箱-9cf" alt="邮箱"/> | **990319383@qq.com**              |
| ![QQ群](https://img.shields.io/badge/QQ群-1072901252-orange) | 群文件有 MySQL SM4 国密算法扩展包<br>当前群人数：5 |


