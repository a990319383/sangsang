package com.sangsang.test;

import com.sangsang.config.properties.SangSangProperties;
import com.sangsang.util.*;
import com.sangsang.visitor.dbencrtptor.DBDencryptStatementVisitor;
import net.sf.jsqlparser.statement.Statement;
import org.junit.jupiter.api.Test;

import java.util.*;

/**
 * @author liutangqi
 * @date 2024/4/2 15:22
 */
//@ContextConfiguration(classes = {TableCache.class})
public class EncryptorDbTest {
    //------------select 解密 测试语句--------------

    //嵌套查询 ，带* ，where 条件带() 带or
    String s1 = "select tu.*, tm.menu_name from tb_user tu left join tb_menu tm on tu.id = tm.id where tu.phone like ? and tu.phone = ? and tm.menu_name != null and tm.parent_id in (?, ?, ?) or tm.path is not null or (tm.parent_id = ? and tm.create_time is not null )";

    //多层嵌套 带*
    String s2 = "select * from ( select * from tb_user )a where a.id >0 and a.phone = ?";


    //多层嵌套，where 条件中用上一层的字段作为筛选
    String s3 = "select b.ph, b.create_time as btime from ( select menuName, login_name, ph, a.create_time from ( select phone as ph, tu.login_name, tm.create_time, tm.menu_name as menuName from tb_user tu left join tb_menu tm on tu.id = tm.id) a where ph = ? ) b";

    // select (select xxx from ) from
    String s4 = "select tu.phone as ph , menu_name as mName, (select tm2.menu_name from tb_menu tm2 where tm2.id = tm.id and tm2.id = ? and tu.phone = ? ) as m2Name from tb_user tu left join tb_menu tm on tu.id = tm.id";

    //select (select xxx from ) + 嵌套
    String s5 = "select a.* from ( select tu.phone as ph, menu_name as mName, ( select tm2.menu_name from tb_menu tm2 where tm2.id = tm.id) as m2Name, ( select tu.phone from tb_menu tm3 where tm3.id = tu.id and tu.phone = ? ) as m3Ph from tb_user tu left join tb_menu tm on tu.id = tm.id) a";


    // union
    String s6 = "select * from tb_user tu where tu.phone = ? union all select * from tb_user tu2 where tu2.phone = ? union select * from tb_user tu3 where tu3.phone = ?";

    //这里和s3重复了，后面换成其它的
    String s7 = "select b.ph, b.create_time as btime from ( select menuName, login_name, ph, a.create_time from ( select phone as ph, tu.login_name, tm.create_time, tm.menu_name as menuName from tb_user tu left join tb_menu tm on tu.id = tm.id) a where ph = ? ) b";

    // 同一张表一个字段出现多次，但别名不同  （tb_menu 表的 mmenu_name）
    String s8 = "select b.ph, b.create_time as btime from ( select menuName, login_name, ph, a.create_time from ( select phone as ph, tu.login_name, tm.menu_name as menuName, tm.* from tb_user tu left join tb_menu tm on tu.id = tm.id) a where ph = ? ) b";

    //case when
    String s9 = "select phone as ph, case tm.menu_name when '1' then phone else tu.user_name end as xxx, case tu.phone when ? then tu.phone else tm.menu_name end as yyy, case when tu.phone = ? then ? else tm.create_time end as zzz, tu.login_name, tm.menu_name as menuName, tm.* from tb_user tu left join tb_menu tm on tu.id = tm.id";


    // exists
    String s10 = "select * from tb_user tu where exists ( select count(1) from tb_menu tm where tm.id = tu.id and tu.phone = ? and tm.menu_name = tu.phone and tu.phone like '%xxx%' )";

    // select 查询字段 和where 带function  没别名
    String s11 = "select concat(?,tu.phone) from tb_user tu where concat(?,tu.phone) like ?";

    //select 查询字段 和where 带function  有别名
    String s12 = "select concat('xxx:',tu.phone) as ph from tb_user tu where concat(?,tu.phone) like ?";

    // select function 里面存在多个列
    String s13 = "select concat('xxx:', tu.phone , tm.id) as ph from tb_user tu left join tb_menu tm on tu.id = tm.id where concat('yyy:', tu.phone, tm.id) like '1840'";

    //select 嵌套查询，where 条件里面是function 处理后的别名
    String s14 = "select a.* from (select concat('xxx:', tu.phone , tm.id) as ph, tu.* from tb_user tu left join tb_menu tm on tu.id = tm.id where concat('yyy:', tu.phone, tm.id) like '1840')a where a.ph = 'tttt'";

    //select a.* from (select function )
    String s15 = "select a.* from ( select concat(tu.phone,'-',tu.create_time) as fff from tb_user tu )a";

    //where 中带case
    String s16 = "select * from tb_user tu left join tb_menu tm on tu.id = tm.id where tu.phone like ? and case tu.phone when ? then tu.phone like ? when 'xxx' then tm.id > ? end";

    // =  != 时，避免列运算，将Column 另外一边的进行加解密
    String s17 = "SELECT * from tb_user tu WHERE tu.phone = ? and 'xxx' = tu.phone and tu.phone = concat(? ,'yyy') and tu.phone != ? and tu.user_name = ?";

    // in 时，避免列运算，将Column 另外一边的进行加解密
    String s18 = "SELECT * from tb_user tu WHERE tu.phone not in (?,?)";

    // in (select xxx from) 子查询语法   字段和select的字段都是需要加密的
    String s19 = "select tu.* from tb_user tu where tu.phone in ( select t.phone from tb_user t where t.phone = ? )";

    // in (select xxx from) 子查询语法   字段需要加密 ，select的字段不需要加密的
    String s20 = "select tu.* from tb_user tu where tu.phone in ( select t.user_name from tb_user t where t.phone = ? )";

    // in (select xxx from) 子查询语法   字段不需要加密 ，select的字段需要加密的
    String s21 = "select tu.* from tb_user tu where tu.user_name in ( select t.phone from tb_user t where t.phone = ? )";

    // 多字段in   (xxx,yyy) in ( select xxx,yyy from )
    String s22 = "select * from tb_user tu left join tb_menu tm on tu.id = tm.id where (tu.phone,tm.id) in (select tu2.phone ,tu2.id from tb_user tu2 where tu2.phone = ? )";

    // in 前面不是 字段 右边是常量
    String s23 = "select * from tb_user tu where concat(\"aaa\",tu.phone) in (? , ?)";

    // in 前面不是字段  右边是子查询
    String s24 = "select * from tb_user tu where concat(tu.phone,'aaa') in ( select t.phone from tb_user t where t.phone = ? )";

    // 测试convert函数如何拼接的 (JsqlParse 4.4 不支持 convert函数！！！)
    String s25 = "SELECT convert(tu.phone using utf8mb4) from tb_user tu";

    //使用 cast 函数 某些场景下平替 convert 函数 （说的场景就是 AES_DECRYPT 中文解密乱码，点名批评一下）
    String s26 = "select cast(tu.phone as char) ,cast(tu.phone as char) as ppp from tb_user tu";

    //GROUP BY使用密文存储字段时保持密文分组，HAVING使用聚合条件
    String s27 = "SELECT tu.phone, count(1) as nums from tb_user tu group by tu.phone having count(1) > 1";

    //别名中有 ``
    String s28 = "SELECT `phone`,user_name from tb_user where `phone` like ? and phone = ?";

    // on 后面有写死的条件筛选
    String s29 = "select menuName, login_name, ph, a.create_time from ( select phone as ph, tu.login_name, tm.create_time, tm.menu_name as menuName from tb_user tu left join tb_menu tm on tu.id = tm.id and tu.login_name = ? and tu.phone = ?) a";


    // 正则 （select 和 where 条件都有 case when ）
    String s30 = "select tu.login_name , tu.user_name regexp ?, case when tu.phone regexp ? then tu.login_name regexp ? else tu.role_id regexp ? end from tb_user tu where phone REGEXP ?";

    //group_concat
    String s31 = "select group_concat(tu.phone,?) , group_concat(tu.phone) as ppp from tb_user tu left join tb_menu tm on tu.id = tm.id where tu.phone = ? group by tu.id";

    //json函数 (select 1.拼接成json  2.从json中根据key获取value值) todo-ltq
    String s32 = "";

    // 多字段in   (xxx,yyy) in ( (?,?),(?,?) )
    String s33 = "select * from tb_user tu left join tb_menu tm on tu.id = tm.id where (tu.phone,tm.id) in ((?,?),(?,?))";

    // 非Column in (select xxx from )
    String s34 = "select * from tb_user where ? in (select tu.phone from tb_user tu)";

    //非Column 多值in
    String s35 = "select * from tb_user where (?,?) in (select tu.phone ,tu.user_name from tb_user tu)";

    //join 子查询
    String s36 = "select * from tb_user tu left join( select * from tb_menu tm where tm.path = ?)tm_new on tu.phone = tm_new.id";

    // (xxx,yyy) in (select xxx,yyy ) 且上下游加解密算法不一致
    String s37 = "select * from tb_user tu where (tu.user_name,tu.phone,tu.phone) in (select tr.role_name ,tr.role_desc,tr.role_name from tb_role tr)";

    // (xxx) in (select xxx from)  且上下游加解密算法不一致
    String s38 = "select * from tb_user tu where (tu.phone) in (select tr.role_name from tb_role tr)";

    // xxx in (select xxx from)  且上下游加解密算法不一致 （注意：区别于s38，in的左边没括号）
    String s39 = "select * from tb_user tu where tu.phone in (select tr.role_name from tb_role tr)";

    // case when 后面的字段都属于数据库的表，且存在上下游算法不一致的情况
    String s40 = "select case tu.phone when tr.role_name then 1 when tr.role_desc then 2 when 'xxx' then 3 else 4 end , case when tu.phone = tr.role_name then 1 when tu.phone = tr.role_desc then 2 when 'xxx' = tr.role_name then 3 when 'yyy' = tr.role_desc then 4 else 5 end, tu.phone , tr.role_name , tr.role_desc from tb_user tu left join tb_role tr on tu.id = tr.id";

    //select from (union all)
    String s41 = "select * from (SELECT * FROM tb_user tu WHERE tu.phone = ? UNION ALL select * FROM tb_user tu2 WHERE tu2.phone = ? UNION SELECT * FROM tb_user tu3 WHERE tu3.phone = ?)a";

    //on 后面字段对应的算法不一致
    String s42 = "select * from tb_user tb left join tb_role tr on tb.phone = tr.role_name where tb.phone = ?";

    // in 后面字段存在嵌套子查询
    String s43 = "select * from tb_user tu where tu.phone in (select tmp.* from(select tr.role_name from tb_role tr)tmp)";

    //join 一张嵌套的表，且on的字段需要密文存储
    String s44 = "select * from tb_user tu join(select tmp.* from (select * from tb_role)tmp) a on tu.phone = a.role_name";

    //on 的时候存在嵌套 && 其中有字段时密文存储的 && 上游是密文  && 下游字段不是嵌套查询的结果
    String s45 = "select * from tb_user tu1 where tu1.phone in( select tr.role_name from tb_role tr join (select tmp.* from (select * from tb_user)tmp )a on tr.role_name = a.phone )";

    //on 的时候存在嵌套 && 其中有字段时密文存储的 && 上游是密文 && 下游字段是嵌套查询的结果
    String s46 = "select * from tb_user tu1 where tu1.phone in( select a.role_name from tb_user tu join( select tmp.* from ( select * from tb_role)tmp where tmp.role_name = ? )a on tu.phone = a.role_name)";

    // in 后面字段是查询的语句，并且查询的是一个常量 （这种语法本质是无意义的，只是完善程序结构）
    String s47 = "select * from tb_user tu where tu.phone in (select ? from tb_role tr where tr.role_name = ?)";

    //in 后面的字段是查询的嵌套查询的语句，并且查询的是一个常量（这种语法本质是无意义的，只是完善程序结构
    String s48 = "select * from tb_user tu where tu.phone in(select tmp.* from ( select ? from tb_role tr where tr.role_name = ?)tmp)";

    //in 子查询，下游子查询中会使用到上游的表字段  in的时候将上游的解析结果合并到下游
    String s49 = "select * from tb_user tu where tu.phone in (select tr.role_name from tb_role tr where tr.role_name = ? and tr.role_name = tu.phone)";

    //in的一个子查询，子查询中存在嵌套，内层嵌套使用到了in的上游的表字段(注意其中的tu.phone = ?的层级关系)
    //备注：这种语法性能有极大问题，且除mysql外，较多的数据库语法校验相对严格，是不支持这种写法的
    //简单测试了几种数据库： 支持这种语法的数据库（mysql 达梦）  不支持这种语法的数据库（clickhouse oracle）
    String s50 = "select * from tb_user tu where tu.phone in(select tmp.* from ( select ? from tb_role tr where tr.role_name = ? and tu.phone = ?)tmp)";

    //需要访问上层作用域时，上层的作用域是不是第一层
    String s51 = "SELECT a.* FROM(SELECT * FROM tb_user tu WHERE tu.phone IN (SELECT role_name FROM tb_role tr))a JOIN tb_menu tm ON a.id = tm.id";

    // in (select union all) 这种语法，上游phone是需要密文存储的
    String s52 = "SELECT phone FROM tb_user WHERE phone IN( SELECT user_name FROM tb_user UNION ALL SELECT user_name FROM tb_user);";

    //CTE内部查询加解密，外层使用CTE的明文结果集
    String s53 = "WITH x AS (SELECT phone FROM tb_user WHERE phone = ?) SELECT phone FROM x WHERE phone = ?";

    // BETWEEN
    String s54 = "SELECT phone FROM tb_user WHERE phone BETWEEN ? AND ?";

    //where not
    String s55 = "SELECT phone FROM tb_user WHERE NOT phone = ?";

    //IS DISTINCT FROM (这条语句会选出所有 phone 与参数 ? 不同的行。如果 phone 列里存在 NULL 值，且参数 ? 不是 NULL，那么 NULL 的行也会被选中，这点区别于=null )
    String s56 = "SELECT phone FROM tb_user WHERE phone IS DISTINCT FROM ?";

    //any 语法，前面是大于等于这种加密后不满足原条件的关系表达式
    String s57 = "SELECT tu.phone FROM tb_user tu WHERE tu.phone > ANY (SELECT tr.role_name FROM tb_role tr)";

    //any语法，前面是等于这种明文密文都满足一样的条件的关系表达式
    String s58 = "SELECT tu.phone FROM tb_user tu WHERE tu.phone = ANY (SELECT tr.role_name FROM tb_role tr)";

    //HAVING条件中的加密字段
    String s59 = "SELECT count(*) FROM tb_user HAVING max(phone) = ?";

    //全文搜索 这种语法无法兼容，密文存储后，和之前的明文检索出来的东西完全不相干，且 MATCH (phone)这种语法固定，没办法对phone字段解密后后检索
    @Deprecated
    String s60 = "SELECT phone AS phone FROM tb_user WHERE MATCH (phone) AGAINST (?)";

    //括号包裹的join中，on条件存在密文字段和占位符
    String s61 = "select * from (tb_user tu join tb_role tr on tu.phone = tr.role_name and tu.phone = ?)";

    //多层括号join的派生表中存在密文字段占位符，on条件字段的加解密算法不同
    String s62 = "select * from ((select * from tb_user where phone = ?) tu join tb_role tr on tu.phone = tr.role_name)";

    //join的on条件中存在子查询，子查询条件包含密文字段占位符
    String s63 = "select * from tb_user tu join tb_role tr on tr.role_name in (select phone from tb_user where phone = ?)";

    //LATERAL子查询中存在密文字段占位符
    String s64 = "select * from tb_user tu left join lateral (select * from tb_role tr where tr.role_name = tu.phone and tr.role_name = ?) x on (true)";

    //查询项的算术表达式中存在密文存储字段
    String s65 = "SELECT phone + 'x' AS p FROM tb_user";

    //窗口函数的PARTITION BY保持密文分区，ORDER BY中的密文存储字段进行解密
    String s66 = "SELECT row_number() OVER (PARTITION BY phone ORDER BY phone) AS rn, phone FROM tb_user";

    //ORDER BY使用带表名的密文存储字段，不能依赖SELECT别名排序
    String s67 = "SELECT phone AS p FROM tb_user ORDER BY tb_user.phone";

    //GROUP_CONCAT函数内部的ORDER BY中存在密文存储字段
    String s68 = "SELECT group_concat(phone ORDER BY phone) FROM tb_user";

    //TRIM和COLLATE表达式中存在密文存储字段
    String s69 = "SELECT trim(phone), phone COLLATE utf8mb4_bin FROM tb_user";

    //除法表达式中存在密文存储字段
    String s70 = "SELECT phone / 2 AS p FROM tb_user";

    //整除表达式中存在密文存储字段
    String s71 = "SELECT phone DIV 2 AS p FROM tb_user";

    //乘法表达式中存在密文存储字段
    String s72 = "SELECT phone * 2 AS p FROM tb_user";

    //减法表达式中存在密文存储字段
    String s73 = "SELECT phone - 2 AS p FROM tb_user";

    //取模表达式中存在密文存储字段
    String s74 = "SELECT phone % 2 AS p FROM tb_user";

    //普通函数内部的ORDER BY中存在密文存储字段
    String s75 = "SELECT array_agg(phone ORDER BY phone) FROM tb_user";

    //KEEP函数内部的ORDER BY中存在密文存储字段
    String s76 = "SELECT max(phone) KEEP (DENSE_RANK FIRST ORDER BY phone) FROM tb_user";

    //LAG窗口函数的表达式、默认值和ORDER BY中存在密文存储字段
    String s77 = "SELECT lag(phone, 1, phone) OVER (ORDER BY phone) AS p FROM tb_user";

    //窗口函数的聚合项和ORDER BY进行解密，FILTER按条件处理，PARTITION BY保持密文分区
    String s78 = "SELECT count(phone) FILTER (WHERE phone = ?) OVER (PARTITION BY phone ORDER BY phone) AS p FROM tb_user";

    //窗口函数的WITHIN GROUP进行解密，PARTITION BY保持密文分区
    String s79 = "SELECT listagg(phone, ',') WITHIN GROUP (ORDER BY phone) OVER (PARTITION BY phone) AS p FROM tb_user";

    //窗口函数的KEEP进行解密，PARTITION BY保持密文分区
    String s80 = "SELECT max(phone) KEEP (DENSE_RANK FIRST ORDER BY phone) OVER (PARTITION BY phone) AS p FROM tb_user";

    //CAST 函数
    String s81 = "SELECT phone FROM tb_user WHERE CAST(? AS VARCHAR(100)) = phone";

    // oracle 递归
    String s82 = "SELECT phone FROM tb_user START WITH phone = ? CONNECT BY PRIOR id = role_id";

    //临时测试sql
    String s_test_tmp = "select phone ph ,id as iii,'?' from tb_user where phone = ?";

    // -----------------insert 测试语句---------------------
    String i1 = "insert into tb_user(id, user_name ,phone) values(1,?,'18243512315'),(2,'南瓜',?)";

    // insert select 语句
    String i2 = "insert into tb_user(user_name,phone) ( select user_name,phone from tb_user tu where tu.phone = ? )";
    // ON DUPLICATE KEY UPDATE
    String i3 = "insert into tb_user (user_name,login_name,phone) values (?,?,?) ON DUPLICATE KEY UPDATE user_name = values(user_name), login_name = values(login_name), phone = values(phone), update_time = now()";

    // insert 语句没有指定字段，autoFill=false时直接抛出FieldException；autoFill=true且成功读取数据库元数据时，可以根据真实字段顺序补全
    //备注：autoFill=true但未读取到tb_user真实元数据时，当前可能按照扫描实体的字段缓存补全，无法保证和数据库物理列顺序一致，后续单独调整
    //业务开发最好不要这样写，一旦表结构变更，字段数不对了，这个sql就报错了
    String i4 = "insert into tb_user_not_exist values( ?,?,?,?,?,?,?,?)";

    //insert select ,其中insert语句和select语句中对应的字段，一个密文存储，一个明文存储，也有两个都是密文存储的
    String i5 = "insert into tb_user(user_name,phone,login_name) (select phone, phone,(select tu2.phone from tb_user tu2 where tu2.id = tu.id) from tb_user tu where tu.phone is not null )";

    //insert 单个值
    String i6 = "insert into tb_user(id, user_name ,phone) values(?,?,?)";

    //insert into 表 缺字段，并且子查询是select *   插入表没密文，select表有密文
    String i7 = "insert into tb_user_bak(select * from tb_user)";

    //insert into 表 缺字段，并且子查询是select *   插入表有密文，select表没密文
    String i8 = "insert into tb_user(select * from tb_user_bak)";

    //insert into 表 缺字段，并且子查询是select 别名.*  插入表没密文，select表有密文
    String i9 = "insert into tb_user_bak(select t.* from tb_user t)";

    //insert into 表 缺字段，并且子查询是select 别名.*  插入表有密文，select表没密文
    String i10 = "insert into tb_user(select t.* from tb_user_bak t)";

    // insert into 表 缺字段，并且子查询是select a.* from (select ) ，这里a是一个虚拟表，将*补齐的方式不同
    String i11 = "insert into tb_user_bak(select a.* from (select * from tb_user)a)";

    // insert into 表 缺字段，并且子查询是select a.* from (select ) ，这里a是一个虚拟表，将*补齐的方式不同 并且insert 和select的都是需要密文存储的
    String i12 = "insert into tb_user(select a.* from (select * from tb_user)a)";

    // 这里tb_user后面只跟了一个字段（PS：Jsalparser对这种语法的解析有所不同）
    String i13 = "INSERT INTO tb_user(phone) VALUES (?)";

    //类似i13，这里后面的values是多个
    String i14 = "INSERT INTO tb_user(phone) VALUES (?),(?)";

    // ON DUPLICATE KEY UPDATE 更新加密字段
    String i15 = "INSERT INTO tb_user(phone,user_name) VALUES (?,?) ON DUPLICATE KEY UPDATE phone = ?";

    // ON CONFLICT DO UPDATE 更新加密字段
    String i16 = "INSERT INTO tb_user(phone,user_name) VALUES (?,?) ON CONFLICT (phone) DO UPDATE SET phone = ?";

    // ON DUPLICATE KEY UPDATE使用insert分支中其它字段的值，phone用的是user_name的插入值，user_name用的是phone的插入值，这种写法应该没有使用场景，所以不去费劲兼容这种语法
    @Deprecated
    String i17 = "INSERT INTO tb_user(phone,user_name) VALUES (?,?) ON DUPLICATE KEY UPDATE phone = values(user_name), user_name = values(phone)";

    //insert select 里面有union all
    String i18 = "INSERT INTO tb_user(phone) SELECT user_name FROM tb_user UNION ALL SELECT user_name FROM tb_user;";

    //INSERT RETURNING返回密文字段
    String i19 = "INSERT INTO tb_user(phone,user_name) VALUES (?,?) RETURNING phone";

    //INSERT OUTPUT返回inserted伪表中的密文字段，并带别名
    String i20 = "INSERT INTO tb_user(phone,user_name) OUTPUT inserted.phone AS ph VALUES (?,?)";

    //INSERT OUTPUT返回inserted伪表中的密文字段，并且通过了函数处理
    String i21 = "INSERT INTO tb_user(phone,user_name) OUTPUT concat(inserted.phone,'--') AS phone VALUES (?,?)";

    //INSERT SET语法中设置密文存储字段，复用UPDATE SET的加密逻辑
    String i22 = "INSERT INTO tb_user SET phone = ?, user_name = ?";

    //INSERT SELECT将窗口函数的完整结果写入密文存储字段
    String i23 = "INSERT INTO tb_user(phone) SELECT row_number() OVER (ORDER BY user_name) FROM tb_user";

    //INSERT SELECT将GROUP_CONCAT的完整结果写入密文存储字段
    String i24 = "INSERT INTO tb_user(phone) SELECT group_concat(user_name ORDER BY user_name) FROM tb_user";

    //UPSERT VALUES语法
    String up1 = "UPSERT INTO tb_user(id,phone) VALUES(?,?)";

    //REPLACE SET语法
    String up2 = "REPLACE INTO tb_user SET id = ?, phone = ?";
    // --------------delete 测试语句 ---------------

    // delet join
    String d1 = "delete tu,tm from tb_user tu join tb_menu tm on tu.id = tm.id where tu.phone = ?";

    // delte 一张表
    String d2 = "delete from tb_user where phone like '%xxx%'";

    //delete的join on条件中存在密文字段
    String d3 = "DELETE t FROM tb_user t JOIN tb_user s ON t.phone = ? WHERE t.id = ?";

    //delete的join on条件中存在子查询，子查询条件包含密文字段占位符
    String d4 = "delete tu from tb_user tu join tb_role tr on tr.role_name in (select phone from tb_user where phone = ?) where (tu.id = tr.id)";

    //delete join使用派生表，派生表中存在密文字段占位符
    String d5 = "delete tu from tb_user tu join (select id, role_name from tb_role where role_name = ?) tr on tu.id = tr.id where (tu.id = ?)";

    //DELETE RETURNING返回目标表全部字段
    String d6 = "DELETE FROM tb_user WHERE id = ? RETURNING *";

    //DELETE OUTPUT返回deleted伪表全部字段
    String d7 = "DELETE tb_user OUTPUT deleted.* FROM tb_user WHERE id = ?";

    // --------------update 测试语句 ---------------

    //update 联表  set的时候存在 其它表的值，也存在常量值
    //左边不需要加密，右边需要
    //左右两边都需要加密
    //左边需要加密，右边不需要
    String u1 = "update tb_user tu join tb_menu tm on tu.id = tm.id set tm.menu_name = tm.`path` , tu.phone = tm.path , tu.phone = tm.menu_name , tu.phone = ? where tu.phone like ?";

    //update 联多张表  set的时候存在 其它表的值，也存在常量值
    String u2 = "update tb_user tu join tb_menu tm on tu.id = tm.id join tb_user tu2 on tu.id = tu2.id set tu.phone = tm.`path` , tm.menu_name = ? where tu.phone like ?";

    //update 一张表
    String u3 = "update tb_user set create_time = now(), phone = ? where phone = ?";

    String u4 = "UPDATE tb_user SET phone = ?, user_name = ?, login_pwd = ? WHERE id = ?";

    //联表update，且存在对应字段加解密算法不一致的情况
    String u5 = "update tb_role tr join tb_user tu on tr.id = tu.id set tr.role_name = tu.phone, tr.role_desc = tu.phone , tr.role_name = tu.user_name where tr.id = 1";

    //update的时候，字段右侧是函数
    String u6 = "UPDATE tb_user SET phone = concat(?, 'x') WHERE id = ?";

    //update的where条件中使用BETWEEN
    String u7 = "UPDATE tb_user SET phone = ? WHERE phone BETWEEN ? AND ?";

    //update的join on条件中存在密文字段
    String u8 = "UPDATE tb_user t JOIN tb_user s ON t.phone = ? SET t.user_name = ? WHERE t.id = ?";

    //update不带where条件，join的on条件中存在密文字段占位符
    String u9 = "update tb_user t join tb_user s on t.phone = ? set t.user_name = concat(s.user_name, '')";

    //UPDATE FROM后继续join，on条件的子查询中存在密文字段占位符
    String u10 = "update tb_user tu set tu.user_name = su.user_name from tb_user su join tb_role tr on tr.role_name in (select phone from tb_user where phone = ?) where (tu.id = su.id)";

    //UPDATE FROM使用派生表，派生表中存在密文字段占位符
    String u11 = "update tb_user tu set tu.user_name = su.user_name from (select id, user_name from tb_user where phone = ?) su where (tu.id = su.id)";

    //UPDATE RETURNING返回带别名的密文字段
    String u12 = "UPDATE tb_user SET user_name = ? WHERE id = ? RETURNING phone AS returnedPhone";

    //UPDATE OUTPUT同时返回inserted和deleted伪表中的密文字段
    String u13 = "UPDATE tb_user SET user_name = ? OUTPUT inserted.phone AS newPhone, deleted.phone AS oldPhone WHERE id = ?";

    //UPDATE RETURNING INTO在赋值给命名变量前解密密文字段
    String u14 = "UPDATE tb_user SET user_name = ? WHERE id = ? RETURNING phone INTO out_phone";

    //UPDATE OUTPUT INTO 到具体的一张表里面
    String u15 = "UPDATE tb_user SET user_name = ?, login_name = ?, login_pwd = ?, phone = ?, role_id = ? OUTPUT inserted.user_name, inserted.phone INTO tb_user_bak (user_name, phone) WHERE id = ?";

    //UPDATE RETURNING INTO 存在别名
    String u16 = "UPDATE TB_USER tu SET user_name = ? WHERE tu.id = ? RETURNING *";

    //UPDATE OUTPUT 存在别名
    String u17 = "UPDATE TB_USER tu SET user_name = ? OUTPUT inserted.* WHERE tu.id = ?";

    //UPDATE将加法表达式的完整结果写入密文存储字段
    String u18 = "UPDATE tb_user SET phone = id + 1 WHERE id = ?";

    //UPDATE将除法表达式的完整结果写入密文存储字段
    String u19 = "UPDATE tb_user SET phone = id / 2 WHERE id = ?";

    //UPDATE将整除表达式的完整结果写入密文存储字段
    String u20 = "UPDATE tb_user SET phone = id DIV 2 WHERE id = ?";

    //UPDATE将乘法表达式的完整结果写入密文存储字段
    String u21 = "UPDATE tb_user SET phone = id * 2 WHERE id = ?";

    //UPDATE将减法表达式的完整结果写入密文存储字段
    String u22 = "UPDATE tb_user SET phone = id - 1 WHERE id = ?";

    //UPDATE将取模表达式的完整结果写入密文存储字段
    String u23 = "UPDATE tb_user SET phone = id % 2 WHERE id = ?";

    //UPDATE将TRIM表达式的完整结果写入密文存储字段
    String u24 = "UPDATE tb_user SET phone = trim(user_name) WHERE id = ?";

    //UPDATE将COLLATE表达式的完整结果写入密文存储字段
    String u25 = "UPDATE tb_user SET phone = user_name COLLATE utf8mb4_bin WHERE id = ?";

    //update set 后面是case 字段 when条件
    String u26 = "update tb_user tu join tb_role tr on tu.id = tr.id set tr.role_name = case tu.phone when ? then concat(tu.phone,'1') else concat(tu.phone,'2') end where tu.id = 1";

    //update set 后面是 case when条件
    String u27 = "update tb_user tu join tb_role tr on tu.id = tr.id set tr.role_name = case when tu.phone = '1' then concat(tu.phone,'1') when tu.phone = '2' then concat(tu.phone,'2') else concat(tu.phone,'3') end where tu.id = 1";

    //MERGE的ON、UPDATE和INSERT分支
    String m1 = "MERGE INTO tb_user AS t USING tb_user AS s ON(t.phone = ?) WHEN MATCHED THEN UPDATE SET phone = ? WHEN NOT MATCHED THEN INSERT (id, phone) VALUES (?, ?)";

//----------------------------------------测试单条sql分割线---------------------------------------------------------

    /**
     * db模式下测试指定sql
     *
     * @author liutangqi
     * @date 2025/3/6 15:17
     * @Param []
     **/
    @Test
    public void testdbEncryptor() throws Exception {
        //设置测试配置
        SangSangProperties sangSangProperties = CacheTestHelper.buildTestProperties();
        //初始化缓存
        CacheTestHelper.testInit(sangSangProperties);

        //需要测试的sql
        String sql = s82;
        System.out.println("----------------------------------------------------------------------------");
        System.out.println(sql);
        System.out.println("----------------------------------------------------------------------------");

        //开始解析sql
        Statement statement = JsqlparserUtil.parse(sql);

        DBDencryptStatementVisitor DBDencryptStatementVisitor = new DBDencryptStatementVisitor();
        statement.accept(DBDencryptStatementVisitor);
        System.out.println("----------------------------------------------------------------------------");
        System.out.println((DBDencryptStatementVisitor.getResultSql()));
        System.out.println("----------------------------------------------------------------------------");

    }

//----------------------------------------校验当前程序是否正确分割线---------------------------------------------------------

    //需要测试的sql
    List<String> sqls = Arrays.asList(s1, s2, s3, s4, s5, s6, s7, s8, s9, s10, s11, s12, s13, s14, s15, s16, s17, s18, s19,
            s20, s21, s22, s23, s24, s25, s26, s27, s28, s29, s30, s31, s33, s34, s35, s36, s37, s38, s39, s40, s41, s42,
            s43, s44, s45, s46, s47, s48, s49, s50, s51, s52, s53, s54, s55, s56, s57, s58, s59, s61, s62, s63, s64,
            s65, s66, s67, s68, s69, s70, s71, s72, s73, s74, s75, s76, s77, s78, s79, s80, s81, s82,
            i1, i2, i3, i5, i6, i7, i8, i9, i10, i11, i12, i13, i14, i15, i16, i18, i19, i20, i21, i22, i23, i24,//i4 autoFill=false时预期抛出异常，i17已废弃
            up1, up2,
            d1, d2, d3, d4, d5, d6, d7,
            u1, u2, u3, u4, u5, u6, u7, u8, u9, u10, u11, u12, u13, u14, u15, u16, u17, u18, u19, u20, u21, u22, u23, u24, u25, u26, u27,
            m1
    );

    /**
     * 校验db模式下处理是否正确
     * 哥们儿，来对答案了
     *
     * @author liutangqi
     * @date 2025/3/6 15:02
     * @Param []
     **/
    @Test
    public void dbCheck() throws Exception {
        //设置测试配置
        SangSangProperties sangSangProperties = CacheTestHelper.buildTestProperties();
        //初始化缓存
        CacheTestHelper.testInit(sangSangProperties);

        for (int i = 0; i < sqls.size(); i++) {
            String sql = sqls.get(i);
            //开始解析sql
            Statement statement = JsqlparserUtil.parse(sql);

            DBDencryptStatementVisitor DBDencryptStatementVisitor = new DBDencryptStatementVisitor();
            statement.accept(DBDencryptStatementVisitor);
            String resultSql = DBDencryptStatementVisitor.getResultSql();

            //找答案
            String answer = AnswerUtil.readDBAnswerToFile(this, sql);
            String sqlFieldName = ReflectUtils.getFieldNameByValue(this, sql);
            if (StringUtils.isBlank(answer)) {
                System.out.println("这个sql没答案，自己检查，然后把正确答案给录到com.sangsang.answer.standard下面 :" + sqlFieldName);
                System.out.println("原始sql: " + sql);
                return;
            }
            if (StringUtils.sqlEquals(answer.trim(), resultSql)) {
                System.out.println("成功: " + sqlFieldName);
            } else {
                System.out.println("错误: " + sqlFieldName);
                System.out.println("原始sql: " + sql);
                System.out.println("-------------------------------------------------------");
                System.out.println("正确答案： " + answer);
                System.out.println("-------------------------------------------------------");
                System.out.println("当前答案： " + resultSql);
                return;
            }
        }
    }


//----------------------------------------写入处理好的答案分割线---------------------------------------------------------
//-----------------标准答案存储路径：com.sangsang.answer.standard
//-----------------此处答案输出路径：com.sangsang.answer.current

    /**
     * 将db模式下处理好的结果答案写入到文件中
     *
     * @author liutangqi
     * @date 2025/3/6 13:18
     * @Param []
     **/
    @Test
    public void dbAnswerWrite() throws Exception {
        //设置测试配置
        SangSangProperties sangSangProperties = CacheTestHelper.buildTestProperties();
        //初始化缓存
        CacheTestHelper.testInit(sangSangProperties);

        for (String sql : sqls) {
            //开始解析sql
            Statement statement = JsqlparserUtil.parse(sql);

            DBDencryptStatementVisitor DBDencryptStatementVisitor = new DBDencryptStatementVisitor();
            statement.accept(DBDencryptStatementVisitor);
            String resultSql = DBDencryptStatementVisitor.getResultSql();
            AnswerUtil.writeDBAnswerToFile(this, sql, resultSql);
        }
    }


    @Test
    public void otherTest() throws Exception {

    }

}
