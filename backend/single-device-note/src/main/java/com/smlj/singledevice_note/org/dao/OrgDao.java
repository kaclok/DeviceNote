package com.smlj.singledevice_note.org.dao;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.smlj.singledevice_note.org.o.TOrg;
import com.smlj.singledevice_note.org.o.TUserOrg;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 组织架构库（10.8.54.24:5432/org，public 模式）只读查询。
 * ⚠️ 类级 @DS 切库：调用链上不可再包 @Transactional（事务内切库失效，同 CCGHT / JtWeighDao 的坑）。
 */
@DS("org")
@Mapper
@Repository
public interface OrgDao {
    /**
     * 查子组织列表，走闭包表 t_org_relation，不做递归。
     *
     * @param orgCode          起点组织编码
     * @param isDirectChildren true = 只要直接下级（distance = 1）；
     *                         false = 该组织为根的全部后代（子、孙……任意层级）
     */
    List<TOrg> queryChildren(@Param("org_code") String orgCode,
                             @Param("is_direct_children") boolean isDirectChildren);

    /**
     * 查某组织的人员列表。
     *
     * @param orgCode        组织编码
     * @param isDirect       true = 只要挂在本组织的人；false = 本组织 + 全部下级组织（闭包表展开）
     * @param isNeedHistory  true = 含历史任职（end_time 非空的也返回）；false = 只看在任
     */
    List<TUserOrg> queryUsers(@Param("org_code") String orgCode,
                              @Param("is_direct") boolean isDirect,
                              @Param("is_need_history") boolean isNeedHistory);
}
