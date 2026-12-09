package com.sangsang.visitor.dbencrtptor;

import com.sangsang.cache.encryptor.EncryptorInstanceCache;
import com.sangsang.domain.annos.encryptor.FieldEncryptor;
import com.sangsang.domain.constants.NumberConstant;
import com.sangsang.domain.constants.SqlConstant;
import com.sangsang.domain.constants.SymbolConstant;
import com.sangsang.domain.dto.BaseDEcryptParseTable;
import com.sangsang.domain.dto.BaseFieldParseTable;
import com.sangsang.domain.dto.FieldInfoDto;
import com.sangsang.domain.enums.EncryptorFunctionEnum;
import com.sangsang.util.CollectionUtils;
import com.sangsang.util.ExpressionsUtil;
import com.sangsang.util.JsqlparserUtil;
import com.sangsang.util.visitor.EncryptorDbVisitorUtil;
import com.sangsang.visitor.fieldparse.FieldParseParseTableSelectVisitor;
import lombok.Getter;
import net.sf.jsqlparser.expression.*;
import net.sf.jsqlparser.expression.operators.arithmetic.*;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.conditional.XorExpression;
import net.sf.jsqlparser.expression.operators.relational.*;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.AllColumns;
import net.sf.jsqlparser.statement.select.AllTableColumns;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.Select;

import java.util.*;

/**
 * 将每一项字段  如果需要加密的，则进行加密
 * 备注：目前主要对Column 类型进行了处理
 *
 * @author liutangqi
 * @date 2024/2/29 16:50
 */
public class DBDecryptExpressionVisitor extends BaseDEcryptParseTable implements ExpressionVisitor {
    /**
     * 列经过处理后的别名
     * 当字段经过加解密函数处理后，这个值就会被赋值
     * 注意:这里的getter方法获取到的别名，如果别名不需要额外处理，返回的是原有的别名
     */
    @Getter
    private Alias alias;

    /**
     * 经过加解密处理后的表达式，如果没有处理过，则这个字段为null
     * 注意：这里getter方法不能像Transformation一样获取后立马清除，达到visitor复用的效果，因为visitor里面除了处理后的表达式还有其他属性，如果处理后删除的话，会导致其它属性错乱
     * 这里也不能立即把其它属性给清除了，因为其它的属性在下游的其它地方可能会有使用
     **/
    @Getter
    private Expression processedExpression;

    /**
     * 获取当前层的解析对象
     * 只有DML有返回值的时候才会调用这个
     *
     * @author liutangqi
     * @date 2026/11/20 16:39
     * @Param [baseFieldParseTable, encryptorFunctionEnum, upstreamFieldEncryptor]
     **/
    public static DBDecryptExpressionVisitor newInstanceCurLayer(BaseFieldParseTable baseFieldParseTable,
                                                                 EncryptorFunctionEnum encryptorFunctionEnum,
                                                                 FieldEncryptor upstreamFieldEncryptor,
                                                                 Table returnTable) {
        return new DBDecryptExpressionVisitor(baseFieldParseTable.getLayer(),
                encryptorFunctionEnum,
                upstreamFieldEncryptor,
                baseFieldParseTable.getLayerSelectTableFieldMap(),
                baseFieldParseTable.getLayerFieldTableMap(),
                returnTable);
    }

    /**
     * 获取当前层的解析对象
     * （一般是上层节点调用）
     *
     * @author liutangqi
     * @date 2025/2/28 23:09
     * @Param [baseFieldParseTable, alias, expression]
     **/
    public static DBDecryptExpressionVisitor newInstanceCurLayer(BaseFieldParseTable baseFieldParseTable,
                                                                 EncryptorFunctionEnum encryptorFunctionEnum,
                                                                 FieldEncryptor upstreamFieldEncryptor) {
        return new DBDecryptExpressionVisitor(baseFieldParseTable.getLayer(),
                encryptorFunctionEnum,
                upstreamFieldEncryptor,
                baseFieldParseTable.getLayerSelectTableFieldMap(),
                baseFieldParseTable.getLayerFieldTableMap(),
                null);
    }

    /**
     * 获取当前层的解析对象
     * （一般是当前节点调用，当前节点调用请不用直接accept(this),每个节点处理完毕的alias 和expression 需要单独保存，复用会导致错乱）
     * 注意：当前节点调用的时候，可能上游对应字段的注解不为空，但是再次创建实例时，这里将上游字段注解进行了清空
     *
     * @author liutangqi
     * @date 2025/2/28 23:09
     * @Param [baseFieldParseTable, expression]
     **/
    public static DBDecryptExpressionVisitor newInstanceCurLayer(BaseDEcryptParseTable baseDEcryptParseTable) {
        return new DBDecryptExpressionVisitor(
                baseDEcryptParseTable.getLayer(),
                baseDEcryptParseTable.getEncryptorFunctionEnum(),
                //注意：baseDEcryptParseTable的上游对应字段，到这里了就不是当前表达式的上游对应字段了，所以这里进行了清空
                null,
                baseDEcryptParseTable.getLayerSelectTableFieldMap(),
                baseDEcryptParseTable.getLayerFieldTableMap(),
                //这里注意一下，一旦有一层里面出现了outputTable，说明当前sql涉及到了DML 返回值的，所以需要一直传递下去
                baseDEcryptParseTable.getOutputTable());
    }

    private DBDecryptExpressionVisitor(int layer,
                                       EncryptorFunctionEnum encryptorFunctionEnum,
                                       FieldEncryptor upstreamFieldEncryptor,
                                       Map<Integer, Map<String, List<FieldInfoDto>>> layerSelectTableFieldMap,
                                       Map<Integer, Map<String, List<FieldInfoDto>>> layerFieldTableMap,
                                       Table outputTable) {
        super(layer, encryptorFunctionEnum, upstreamFieldEncryptor, layerSelectTableFieldMap, layerFieldTableMap, outputTable);
    }

    @Override
    public void visit(BitwiseRightShift aThis) {

    }

    @Override
    public void visit(BitwiseLeftShift aThis) {

    }

    @Override
    public void visit(NullValue nullValue) {

    }

    /**
     * 对于function的进行加密
     * 这里有个特殊点，JSqlparser当前版本语法解析做的不是很好，ON DUPLICATE KEY UPDATE 后面的values解析成了一个函数，这里需要单独处理
     * values()这个函数很特殊，入参只能是字段，不能增加任何的函数处理
     *
     * @author liutangqi
     * @date 2024/3/15 10:05
     * @Param [function]
     **/
    @Override
    public void visit(Function function) {
        //1.values函数很特殊，ON DUPLICATE KEY UPDATE 这种语法后面的values是解析成函数function了，这里的值是指取的是insert的这个字段=后面的值
        //比如 values(phone) 发生冲突时修改的值就是insert的时候phone后面的值，所以这里values后面是不能处理的
        if (SymbolConstant.VALUES.equalsIgnoreCase(function.getName())) {
            return;
        }

        //2.处理function里面的参数
        List<Expression> disposeParameters = new ArrayList<>();
        ExpressionList<Expression> parameters = Optional.ofNullable((ExpressionList<Expression>) function.getParameters()).orElse(new ExpressionList<>());
        for (Expression parameter : parameters) {
            DBDecryptExpressionVisitor sDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
            parameter.accept(sDecryptExpressionVisitor);
            disposeParameters.add(Optional.ofNullable(sDecryptExpressionVisitor.getProcessedExpression()).orElse(parameter));
        }
        if (function.getParameters() != null) {
            function.setParameters(new ExpressionList(disposeParameters));
        }

        //3.处理函数内部的排序字段
        EncryptorDbVisitorUtil.orderByElements(function.getOrderByElements(), this);

        //4.处理KEEP语法中的排序字段
        Optional.ofNullable(function.getKeep()).ifPresent(p -> p.accept(this));

        //5.如果存在上游表达式，则需要对整个function处理一次
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(function, this);
    }

    @Override
    public void visit(SignedExpression signedExpression) {

    }

    /**
     * update tb set xxx = ? 这种语法的?
     *
     * @author liutangqi
     * @date 2025/3/13 11:08
     * @Param [jdbcParameter]
     **/
    @Override
    public void visit(JdbcParameter jdbcParameter) {
        //注意：这种是常量，肯定不是密文存储，头上肯定没注解，所以下面 currentFieldEncryptor 是null
        Expression disposeExp = this.getEncryptorFunctionEnum()
                .getFun()
                .dispose(this.getUpstreamFieldEncryptor(), null, jdbcParameter);
        //处理结果赋值
        this.processedExpression = disposeExp;
    }

    @Override
    public void visit(JdbcNamedParameter jdbcNamedParameter) {

    }

    @Override
    public void visit(DoubleValue doubleValue) {

    }

    @Override
    public void visit(LongValue longValue) {

    }

    @Override
    public void visit(HexValue hexValue) {

    }

    @Override
    public void visit(DateValue dateValue) {

    }

    @Override
    public void visit(TimeValue timeValue) {

    }

    @Override
    public void visit(TimestampValue timestampValue) {

    }

    /**
     * 括号括起来的一堆条件
     *
     * @author liutangqi
     * @date 2025/3/1 13:41
     * @Param [parenthesis]
     **/
    @Override
    public void visit(Parenthesis parenthesis) {
        //解析括号括起来的表达式
        Expression exp = parenthesis.getExpression();
        //注意：这里不能使用DBDecryptExpressionVisitor.newInstanceCurLayer(this)，因为这个方法会把上游对应的表达式清空，这里需要将上游对应表达式继续往下传递
        DBDecryptExpressionVisitor sDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, this.getEncryptorFunctionEnum(), this.getUpstreamFieldEncryptor());
        exp.accept(sDecryptExpressionVisitor);
        parenthesis.setExpression(Optional.ofNullable(sDecryptExpressionVisitor.getProcessedExpression()).orElse(exp));
    }

    @Override
    public void visit(StringValue stringValue) {
        //注意：这种是常量，肯定不是密文存储，头上肯定没注解，所以下面 currentFieldEncryptor 是null
        Expression disposeExp = this.getEncryptorFunctionEnum()
                .getFun()
                .dispose(this.getUpstreamFieldEncryptor(), null, stringValue);
        //处理结果赋值
        this.processedExpression = disposeExp;
    }

    @Override
    public void visit(Addition addition) {
        JsqlparserUtil.visitDbBinaryExpression(this, addition);
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(addition, this);
    }

    @Override
    public void visit(Division division) {
        JsqlparserUtil.visitDbBinaryExpression(this, division);
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(division, this);
    }

    @Override
    public void visit(IntegerDivision division) {
        JsqlparserUtil.visitDbBinaryExpression(this, division);
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(division, this);
    }

    @Override
    public void visit(Multiplication multiplication) {
        JsqlparserUtil.visitDbBinaryExpression(this, multiplication);
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(multiplication, this);
    }

    @Override
    public void visit(Subtraction subtraction) {
        JsqlparserUtil.visitDbBinaryExpression(this, subtraction);
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(subtraction, this);
    }

    @Override
    public void visit(AndExpression andExpression) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, andExpression);
    }

    @Override
    public void visit(OrExpression orExpression) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, orExpression);
    }

    @Override
    public void visit(XorExpression xorExpression) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, xorExpression);
    }

    /**
     * 这种语法，密文不满足明文的比较关系，所以只能对原字段进行解密
     *
     * @author liutangqi
     * @date 2026/11/9 16:11
     * @Param [between]
     **/
    @Override
    public void visit(Between between) {
        //1.判断between左边的字段是否需要密文存储
        FieldEncryptor leftFieldEncryptor = JsqlparserUtil.needEncryptFieldEncryptor(between.getLeftExpression(), this);
        if (leftFieldEncryptor == null) {
            return;
        }
        //2.对左边的字段进行解密处理
        Expression decryptionExp = EncryptorInstanceCache.<Expression>getInstance(leftFieldEncryptor.value()).decryption(between.getLeftExpression());
        //3.赋值
        between.setLeftExpression(decryptionExp);
    }

    @Override
    public void visit(OverlapsCondition overlapsCondition) {

    }

    /**
     * select 语句中存在 case when 字段 = xxx then 这种语法的时候， 其中字段=xxx 会走这里的解析
     * where 语句中的 = 也会走这里解析
     *
     * @author liutangqi
     * @date 2024/7/30 16:49
     * @Param [equalsTo]
     **/
    @Override
    public void visit(EqualsTo equalsTo) {
        //db模式处理比较的表达式
        JsqlparserUtil.visitComparisonOperator(this, equalsTo);
    }

    /**
     * 大于的处理
     * 注意：大于，小于 也不能单独只加密常量的那部分，数值类型的字符串加密后是无法用于大于等于判断的，所以下面不能改成 JsqlparserUtil.visitComparisonOperator(this, greaterThan);
     *
     * @author liutangqi
     * @date 2025/7/3 9:22
     * @Param [greaterThan]
     **/
    @Override
    public void visit(GreaterThan greaterThan) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, greaterThan);
    }

    @Override
    public void visit(GreaterThanEquals greaterThanEquals) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, greaterThanEquals);
    }

    /**
     * in的处理比较复杂，大部分情况下，根据左边不同的类型处理右边的列，可以有效解决索引失效的问题
     * 语法1： xxx in (?,?)
     * 语法2： xxx in (select xxx from )
     * 语法3： ? in (select xxx from)
     * 语法4： (xxx,yyy) in ((?,?),(?,?))
     * 语法5： (xxx,yyy) in (select xxx,yyy from )
     * 语法6： concat("aaa",tu.phone) in (? , ?)
     * 语法7： (?,?) in (select xxx,yyy from )
     * 语法8： (xxx) in 左边是一个字段，但是使用括号包裹起来了，右边不管
     *
     * @author liutangqi
     * @date 2025/3/1 13:54
     * @Param [inExpression]
     **/
    @Override
    public void visit(InExpression inExpression) {
        //1.处理左边表达式（一般只需要记录左边需要密文存储的索引(1.1,1.2)，只有特殊情况下才需要对左边进行加解密处理(1.3)）
        Expression leftExpression = inExpression.getLeftExpression();
        //1.1 如果左边表达式是括号包裹起来的，将括号去了看里面的
        if (leftExpression instanceof Parenthesis) {
            leftExpression = ((Parenthesis) leftExpression).getExpression();
        }
        //1.2 记录左边字段需要密文存储的注解（注意：字段的顺序和下标一致，从0开始）
        List<FieldEncryptor> needEncryptFieldEncryptorList = new ArrayList<>();
        //1.3 左边是单列的常量或者是字段列时（对应语法1，语法2，语法3，语法8）
        if ((leftExpression instanceof Column) || (leftExpression instanceof JdbcParameter)) {
            //获取左边表达式是否是 Column 并且需要进行密文存储
            FieldEncryptor leftColumnFieldEncryptor = JsqlparserUtil.needEncryptFieldEncryptor(leftExpression, this);
            //这种情况左边只有一列，下标肯定只有一个，是0
            needEncryptFieldEncryptorList.add(NumberConstant.ZERO, leftColumnFieldEncryptor);
        }
        //1.4 左边是多值字段时（对应语法4，语法5，语法7）
        else if (leftExpression instanceof ParenthesedExpressionList) {
            ParenthesedExpressionList<Expression> leftExpressionList = (ParenthesedExpressionList) leftExpression;
            for (int i = 0; i < leftExpressionList.size(); i++) {
                //记录左边每个字段头上的@FieldEncryptor注解信息
                FieldEncryptor leftColumnFieldEncryptor = JsqlparserUtil.needEncryptFieldEncryptor(leftExpressionList.get(i), this);
                needEncryptFieldEncryptorList.add(i, leftColumnFieldEncryptor);
            }
        }
        //1.5 左边是其它情况时（对应语法6）
        else {
            //这种情况下，不维护左边的密文存储的下标，左右单独处理
            DBDecryptExpressionVisitor leftExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
            leftExpression.accept(leftExpressionVisitor);
            inExpression.setLeftExpression(Optional.ofNullable(leftExpressionVisitor.getProcessedExpression()).orElse(leftExpression));
        }

        //2.处理右边表达式
        Expression rightExpression = inExpression.getRightExpression();
        //2.1 当右边是多列，并且右边也是多列的集合时（对应语法4）
        if ((rightExpression instanceof ParenthesedExpressionList) && (((ParenthesedExpressionList) rightExpression).get(0)) instanceof ExpressionList) {
            ParenthesedExpressionList<ExpressionList> rightExpressionList = (ParenthesedExpressionList<ExpressionList>) rightExpression;
            for (ExpressionList expList : rightExpressionList) {
                for (int i = 0; i < expList.size(); i++) {
                    //根据左边是否明密文的情况处理右边
                    FieldEncryptor leftColumnFieldEncryptor = needEncryptFieldEncryptorList.get(i);
                    DBDecryptExpressionVisitor sDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, leftColumnFieldEncryptor);
                    ((Expression) expList.get(i)).accept(sDecryptExpressionVisitor);
                    //处理结果赋值
                    expList.set(i, Optional.ofNullable(sDecryptExpressionVisitor.getProcessedExpression()).orElse((Expression) expList.get(i)));
                }
            }
        }
        //2.2 当右边是多列的其它情况（对应语法1,语法6）注意：此时左边肯定只有1列
        else if ((rightExpression instanceof ParenthesedExpressionList)) {
            ParenthesedExpressionList<Expression> rightExpressionList = (ParenthesedExpressionList<Expression>) rightExpression;
            //左边肯定只有一列，所以这里get(0)
            FieldEncryptor leftColumnFieldEncryptor = needEncryptFieldEncryptorList.size() > NumberConstant.ZERO ? needEncryptFieldEncryptorList.get(NumberConstant.ZERO) : null;
            for (int i = 0; i < rightExpressionList.size(); i++) {
                //根据左边是否明密文的情况处理右边
                DBDecryptExpressionVisitor sDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, leftColumnFieldEncryptor);
                rightExpressionList.get(i).accept(sDecryptExpressionVisitor);
                //处理结果赋值
                rightExpressionList.set(i, Optional.ofNullable(sDecryptExpressionVisitor.getProcessedExpression()).orElse(rightExpressionList.get(i)));
            }
        }
        //2.3 当右边是子查询时 （对应语法2，语法3，语法5，语法7）
        else if (rightExpression instanceof ParenthesedSelect) {
            ParenthesedSelect rightSelect = (ParenthesedSelect) rightExpression;
            //这种情况右边是一个完全独立的sql，单独解析 注意：子查询是有权限读取上游表字段信息的，所以这里单独解析的时候将上游的解析结果合并到下游
            FieldParseParseTableSelectVisitor fPTableSelectVisitor = FieldParseParseTableSelectVisitor.newInstanceIndividualMap(this);
            rightSelect.accept(fPTableSelectVisitor);
            //对右边的sql进行加解密处理
            DBDecryptSelectVisitor dbDecryptSelectVisitor = DBDecryptSelectVisitor.newInstanceCurLayer(fPTableSelectVisitor, needEncryptFieldEncryptorList);
            rightSelect.accept(dbDecryptSelectVisitor);
        }
        //2.4 其它情况没单独解析右边
        else {
            DBDecryptExpressionVisitor rightExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
            rightExpression.accept(rightExpressionVisitor);
            inExpression.setRightExpression(Optional.ofNullable(rightExpressionVisitor.getProcessedExpression()).orElse(rightExpression));
        }
    }

    @Override
    public void visit(FullTextSearch fullTextSearch) {

    }

    @Override
    public void visit(IsNullExpression isNullExpression) {

    }

    @Override
    public void visit(IsBooleanExpression isBooleanExpression) {
        //解析表达式
        Expression leftExpression = isBooleanExpression.getLeftExpression();
        DBDecryptExpressionVisitor leftExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
        leftExpression.accept(leftExpressionVisitor);
        isBooleanExpression.setLeftExpression(Optional.ofNullable(leftExpressionVisitor.getProcessedExpression()).orElse(leftExpression));
    }

    /**
     * like的处理
     * 注意：这里只能分开处理左右表达式，不能单独只处理右边的常量，因为常量加密后like是无法进行匹配的
     *
     * @author liutangqi
     * @date 2025/7/3 9:20
     * @Param [likeExpression]
     **/
    @Override
    public void visit(LikeExpression likeExpression) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, likeExpression);
    }

    @Override
    public void visit(MinorThan minorThan) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, minorThan);
    }

    @Override
    public void visit(MinorThanEquals minorThanEquals) {
        //db模式处理左右表达式
        JsqlparserUtil.visitDbBinaryExpression(this, minorThanEquals);
    }

    @Override
    public void visit(NotEqualsTo notEqualsTo) {
        //db模式处理比较的表达式
        JsqlparserUtil.visitComparisonOperator(this, notEqualsTo);
    }

    @Override
    public void visit(DoubleAnd doubleAnd) {

    }

    @Override
    public void visit(Contains contains) {

    }

    @Override
    public void visit(ContainedBy containedBy) {

    }


    /**
     * select的每一个查询项
     *
     * @author liutangqi
     * @date 2024/2/29 17:39
     * @Param [column]
     **/
    @Override
    public void visit(Column column) {
        //0.如果当前是DML的返回值的字段,做字段匹配的时候，不使用伪表的伪别名，而用table的别名去做字段匹配，密文存储判断
        Column matchColumn = column;
        if (this.getOutputTable() != null && column.getTable() != null && SqlConstant.SQL_SERVER_RETURN_TABLES.contains(column.getTable().getName().toLowerCase(Locale.ROOT))) {
            matchColumn = ExpressionsUtil.buildColumn(column.getColumnName(), this.getOutputTable());
        }

        //1.判断当前列是否需要密文存储
        FieldEncryptor currentFieldEncryptor = JsqlparserUtil.needEncryptFieldEncryptor(matchColumn, this);

        //2.获取上游列是否需要密文存储
        FieldEncryptor upstreamFieldEncryptor = this.getUpstreamFieldEncryptor();

        //3.将此字段进行加解密处理
        Expression disposeExp = this.getEncryptorFunctionEnum().getFun().dispose(upstreamFieldEncryptor, currentFieldEncryptor, column);
        this.processedExpression = disposeExp;

        //4.别名处理（字段经过加密函数后，如果之前没有别名的话，需要用之前的字段名作为别名，不然ORM映射的时候会无法匹配
        if (!column.toString().equals(disposeExp.toString())) {
            this.alias = Optional.ofNullable(alias).orElse(new Alias(column.getColumnName()));
        }
    }

    /**
     * 场景1：
     * select
     * (select 字段 from xx )
     * from
     * 这种语法
     * 场景2：
     * xxx in (select xxx from tb)
     * 场景3：
     * exists (select xxx from tb)
     *
     * @author liutangqi
     * @date 2024/3/6 17:19
     * @Param [subSelect]
     **/
    @Override
    public void visit(Select subSelect) {
        //这种语法的里面都是单独的语句，所以这里将里层的语句单独解析一次
        //1.采用独立存储空间单独解析合并当前子查询的语法
        FieldParseParseTableSelectVisitor sFieldSelectItemVisitor = FieldParseParseTableSelectVisitor.newInstanceIndividualMap(this);
        subSelect.accept(sFieldSelectItemVisitor);

        //2.利用解析后的表结构Map进行子查询解密处理
        DBDecryptSelectVisitor sDecryptSelectVisitor = DBDecryptSelectVisitor.newInstanceCurLayer(sFieldSelectItemVisitor,
                Arrays.asList(this.getUpstreamFieldEncryptor()));
        subSelect.accept(sDecryptSelectVisitor);
    }

    /**
     * case 字段 when xxx then
     * case when 字段=xxx then
     *
     * @author liutangqi
     * @date 2024/7/30 15:35
     * @Param [caseExpression]
     **/
    @Override
    public void visit(CaseExpression caseExpression) {
        //1.处理case的条件
        Expression switchExpression = caseExpression.getSwitchExpression();
        FieldEncryptor upstreamFieldEncryptor = null;
        if (switchExpression != null) {
            //1.1 如果是字段，则获取这个字段头上注解，作为上游对应字段传给后续的when
            if (switchExpression instanceof Column) {
                upstreamFieldEncryptor = JsqlparserUtil.needEncryptFieldEncryptor((Column) switchExpression, this);
            }
            //1.2 不是字段的话(有可能是个函数)，单独对这个表达式进行解密处理
            else {
                DBDecryptExpressionVisitor expressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
                switchExpression.accept(expressionVisitor);
                caseExpression.setSwitchExpression(Optional.ofNullable(expressionVisitor.getProcessedExpression()).orElse(switchExpression));
            }
        }

        //2.处理when的条件
        if (!CollectionUtils.isEmpty(caseExpression.getWhenClauses())) {
            for (WhenClause whenClause : caseExpression.getWhenClauses()) {
                //2.1 when 语法，对应的上游字段是 case
                Expression whenExpression = whenClause.getWhenExpression();
                DBDecryptExpressionVisitor whenExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, upstreamFieldEncryptor);
                whenExpression.accept(whenExpressionVisitor);
                Optional.ofNullable(whenExpressionVisitor.getProcessedExpression()).ifPresent(whenClause::setWhenExpression);

                //2.2 then语法，对应的上游字段是当前整个表达式的上游字段（比如：update set xxx = case 这种语法场景）
                Expression thenExpression = whenClause.getThenExpression();
                DBDecryptExpressionVisitor thenExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, this.getUpstreamFieldEncryptor());
                thenExpression.accept(thenExpressionVisitor);
                Optional.ofNullable(thenExpressionVisitor.getProcessedExpression()).ifPresent(whenClause::setThenExpression);
            }
        }

        //3.处理else
        Expression elseExpression = caseExpression.getElseExpression();
        if (elseExpression != null) {
            //else 的上游字段也是当前整个表达式的上游字段（比如：update set xxx = case 这种语法场景）
            DBDecryptExpressionVisitor elseExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, this.getUpstreamFieldEncryptor());
            elseExpression.accept(elseExpressionVisitor);
            Optional.ofNullable(elseExpressionVisitor.getProcessedExpression()).ifPresent(caseExpression::setElseExpression);
        }
    }

    @Override
    public void visit(WhenClause whenClause) {
        Expression thenExpression = whenClause.getThenExpression();
        if (thenExpression != null) {
            DBDecryptExpressionVisitor expressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, this.getUpstreamFieldEncryptor());
            thenExpression.accept(expressionVisitor);
            whenClause.setThenExpression(Optional.ofNullable(expressionVisitor.getProcessedExpression()).orElse(thenExpression));
        }

        Expression whenExpression = whenClause.getWhenExpression();
        if (whenExpression != null) {
            DBDecryptExpressionVisitor expressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this, EncryptorFunctionEnum.UPSTREAM_COLUMN, this.getUpstreamFieldEncryptor());
            whenExpression.accept(expressionVisitor);
            whenClause.setWhenExpression(Optional.ofNullable(expressionVisitor.getProcessedExpression()).orElse(whenExpression));
        }
    }

    @Override
    public void visit(ExistsExpression existsExpression) {
        //解析表达式
        Expression rightExpression = existsExpression.getRightExpression();
        DBDecryptExpressionVisitor rightExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
        rightExpression.accept(rightExpressionVisitor);
        existsExpression.setRightExpression(Optional.ofNullable(rightExpressionVisitor.getProcessedExpression()).orElse(rightExpression));
    }

    @Override
    public void visit(MemberOfExpression memberOfExpression) {

    }


    /**
     * any这种语法，对应测试用例s57,s58
     *
     * @author liutangqi
     * @date 2026/11/10 10:58
     * @Param [anyComparisonExpression]
     **/
    @Override
    public void visit(AnyComparisonExpression anyComparisonExpression) {
        //1.异常语法不处理
        Select select = anyComparisonExpression.getSelect();
        if (select == null) {
            return;
        }

        //2.any里面的子查询都是和上游作用域完全不相干的独立语句，所以单独解析
        FieldParseParseTableSelectVisitor fPSelectVisitor = FieldParseParseTableSelectVisitor.newInstanceFirstLayer();
        select.accept(fPSelectVisitor);

        //3.利用单独解析的结果集，对子查询进行密文处理。注意：上游可能会存在对应字段 当上游字段 = any() 时，这时候就需要根据上游字段单独处理
        DBDecryptExpressionVisitor dbDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(fPSelectVisitor, EncryptorFunctionEnum.UPSTREAM_COLUMN, this.getUpstreamFieldEncryptor());
        select.accept(dbDecryptExpressionVisitor);
    }

    @Override
    public void visit(Concat concat) {

    }

    @Override
    public void visit(Matches matches) {

    }

    @Override
    public void visit(BitwiseAnd bitwiseAnd) {

    }

    @Override
    public void visit(BitwiseOr bitwiseOr) {

    }

    @Override
    public void visit(BitwiseXor bitwiseXor) {

    }

    @Override
    public void visit(CastExpression cast) {
        //先单独拆解处理cast函数里面的内容
        Expression leftExpression = cast.getLeftExpression();
        DBDecryptExpressionVisitor expressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
        leftExpression.accept(expressionVisitor);
        Optional.ofNullable(expressionVisitor.getProcessedExpression()).ifPresent(cast::setLeftExpression);

        //如果存在上游表达式，则需要对整个cast处理一次
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(cast, this);
    }


    @Override
    public void visit(Modulo modulo) {
        JsqlparserUtil.visitDbBinaryExpression(this, modulo);
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(modulo, this);
    }

    @Override
    public void visit(AnalyticExpression aexpr) {
        //1.处理窗口函数自身的表达式、偏移量、默认值和FILTER条件
        aexpr.setExpression(EncryptorDbVisitorUtil.expressionDecryption(aexpr.getExpression(), this));
        aexpr.setOffset(EncryptorDbVisitorUtil.expressionDecryption(aexpr.getOffset(), this));
        aexpr.setDefaultValue(EncryptorDbVisitorUtil.expressionDecryption(aexpr.getDefaultValue(), this));
        aexpr.setFilterExpression(EncryptorDbVisitorUtil.expressionDecryption(aexpr.getFilterExpression(), this));

        //2.处理窗口定义中的ORDER BY，兼容两种窗口定义存储结构
        //PARTITION BY直接使用密文列分区时，在不考虑密文冲突和随机加密的情况下与明文分区结果一致，解密反而影响性能，所以这里不处理PARTITION BY
        if (aexpr.getWindowDefinition() == null) {
//            EncryptorDbVisitorUtil.expressionListDecryption(aexpr.getPartitionExpressionList(), this);
            EncryptorDbVisitorUtil.orderByElements(aexpr.getOrderByElements(), this);
        } else {
//            EncryptorDbVisitorUtil.expressionListDecryption(aexpr.getWindowDefinition().getPartitionExpressionList(), this);
            EncryptorDbVisitorUtil.orderByElements(aexpr.getWindowDefinition().getOrderByElements(), this);
        }

        //3.处理WITHIN GROUP中的排序字段
        EncryptorDbVisitorUtil.orderByElements(aexpr.getFuncOrderBy(), this);

        //4.处理KEEP语法中的排序字段
        Optional.ofNullable(aexpr.getKeep()).ifPresent(p -> p.accept(this));

        //5.存在上游字段时，对窗口函数的完整结果进行处理
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(aexpr, this);
    }

    @Override
    public void visit(ExtractExpression eexpr) {

    }

    @Override
    public void visit(IntervalExpression iexpr) {

    }

    @Override
    public void visit(OracleHierarchicalExpression oexpr) {
        Optional.ofNullable(oexpr.getStartExpression())
                .ifPresent(p -> p.accept(this));
        Optional.ofNullable(oexpr.getConnectExpression())
                .ifPresent(p -> p.accept(this));
    }

    @Override
    public void visit(RegExpMatchOperator rexpr) {

    }

    @Override
    public void visit(JsonExpression jsonExpr) {

    }

    @Override
    public void visit(JsonOperator jsonExpr) {

    }

    @Override
    public void visit(UserVariable var) {

    }

    @Override
    public void visit(NumericBind bind) {

    }

    @Override
    public void visit(KeepExpression aexpr) {
        EncryptorDbVisitorUtil.orderByElements(aexpr.getOrderByElements(), this);
    }

    @Override
    public void visit(MySQLGroupConcat groupConcat) {
        //将每一项进行解密处理
        ExpressionList<?> expressionList = groupConcat.getExpressionList();
        List<Expression> newExpressions = new ArrayList<>();
        for (Expression exp : expressionList) {
            DBDecryptExpressionVisitor sDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
            exp.accept(sDecryptExpressionVisitor);
            newExpressions.add(Optional.ofNullable(sDecryptExpressionVisitor.getProcessedExpression()).orElse(exp));
        }

        //替换解密后的表达式
        groupConcat.setExpressionList(new ExpressionList(newExpressions));

        //处理group_concat内部的排序字段
        EncryptorDbVisitorUtil.orderByElements(groupConcat.getOrderByElements(), this);

        //存在上游表达式时，对group_concat的完整结果进行处理
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(groupConcat, this);
    }

    @Override
    public void visit(ExpressionList expressionList) {
        for (int i = 0; i < expressionList.size(); i++) {
            Expression exp = (Expression) expressionList.get(i);
            DBDecryptExpressionVisitor dbDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
            exp.accept(dbDecryptExpressionVisitor);
            expressionList.set(i, Optional.ofNullable(dbDecryptExpressionVisitor.getProcessedExpression()).orElse(exp));
        }
    }

    /**
     * 多字段 in 的时候，左边的多字段会走这里
     * where (xxx,yyy) in ((?,?),(?,?))
     *
     * @author liutangqi
     * @date 2025/3/1 14:11
     * @Param [rowConstructor]
     **/
    @Override
    public void visit(RowConstructor rowConstructor) {


    }


    @Override
    public void visit(RowGetExpression rowGetExpression) {

    }

    @Override
    public void visit(OracleHint hint) {

    }

    @Override
    public void visit(TimeKeyExpression timeKeyExpression) {

    }

    @Override
    public void visit(DateTimeLiteralExpression literal) {

    }

    @Override
    public void visit(NotExpression notExpression) {
        DBDecryptExpressionVisitor dbDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
        notExpression.getExpression().accept(dbDecryptExpressionVisitor);

        notExpression.setExpression(Optional.ofNullable(dbDecryptExpressionVisitor.getProcessedExpression()).orElse(notExpression.getExpression()));
    }

    @Override
    public void visit(NextValExpression aThis) {

    }

    @Override
    public void visit(CollateExpression aThis) {
        aThis.setLeftExpression(EncryptorDbVisitorUtil.expressionDecryption(aThis.getLeftExpression(), this));
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(aThis, this);
    }

    @Override
    public void visit(SimilarToExpression aThis) {

    }

    @Override
    public void visit(ArrayExpression aThis) {

    }

    @Override
    public void visit(ArrayConstructor arrayConstructor) {

    }

    @Override
    public void visit(VariableAssignment variableAssignment) {

    }

    @Override
    public void visit(XMLSerializeExpr xmlSerializeExpr) {

    }

    @Override
    public void visit(TimezoneExpression timezoneExpression) {

    }

    @Override
    public void visit(JsonAggregateFunction jsonAggregateFunction) {

    }

    @Override
    public void visit(JsonFunction jsonFunction) {

    }

    @Override
    public void visit(ConnectByRootOperator connectByRootOperator) {

    }

    @Override
    public void visit(OracleNamedFunctionParameter oracleNamedFunctionParameter) {

    }

    @Override
    public void visit(AllColumns allColumns) {

    }

    @Override
    public void visit(AllTableColumns allTableColumns) {

    }

    @Override
    public void visit(AllValue allValue) {

    }

    /**
     * 对应语法s56
     * SELECT phone FROM tb_user WHERE phone IS DISTINCT FROM ?
     * 这条语句会选出所有 phone 与参数 ? 不同的行。如果 phone 列里存在 NULL 值，且参数 ? 不是 NULL，那么 NULL 的行也会被选中，这点区别于=null
     *
     * @author liutangqi
     * @date 2026/11/9 18:45
     * @Param [isDistinctExpression]
     **/
    @Override
    public void visit(IsDistinctExpression isDistinctExpression) {
        JsqlparserUtil.visitDbBinaryExpression(this, isDistinctExpression);
    }

    @Override
    public void visit(GeometryDistance geometryDistance) {

    }

    @Override
    public void visit(ParenthesedSelect parenthesedSelect) {
    }

    /**
     * convert函数
     *
     * @author liutangqi
     * @date 2025/3/17 16:51
     * @Param [transcodingFunction]
     **/
    @Override
    public void visit(TranscodingFunction transcodingFunction) {
        //处理表达式
        Expression expression = transcodingFunction.getExpression();
        DBDecryptExpressionVisitor dbDecryptExpressionVisitor = DBDecryptExpressionVisitor.newInstanceCurLayer(this);
        expression.accept(dbDecryptExpressionVisitor);

        //处理后的表达式赋值
        transcodingFunction.setExpression(Optional.ofNullable(dbDecryptExpressionVisitor.getProcessedExpression()).orElse(expression));
    }

    @Override
    public void visit(TrimFunction trimFunction) {
        trimFunction.setExpression(EncryptorDbVisitorUtil.expressionDecryption(trimFunction.getExpression(), this));
        trimFunction.setFromExpression(EncryptorDbVisitorUtil.expressionDecryption(trimFunction.getFromExpression(), this));
        this.processedExpression = EncryptorDbVisitorUtil.upstreamExpressionDispose(trimFunction, this);
    }

    @Override
    public void visit(RangeExpression rangeExpression) {

    }

    @Override
    public void visit(TSQLLeftJoin tsqlLeftJoin) {

    }

    @Override
    public void visit(TSQLRightJoin tsqlRightJoin) {

    }
}
