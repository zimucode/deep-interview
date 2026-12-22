package com.deepinterview.skilltree.mapper;

import com.deepinterview.skilltree.domain.KnowledgeNodeRecord;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 知识树节点 Mapper。
 */
@Mapper
public interface KnowledgeNodeMapper {

    String COLUMNS = "id, tree_id, parent_id, code, name, aliases_json, node_type, "
            + "attrs_json, sort_order, created_at, updated_at";

    @Select("SELECT " + COLUMNS + " FROM knowledge_node WHERE tree_id = #{treeId} "
            + "ORDER BY sort_order ASC, id ASC")
    List<KnowledgeNodeRecord> findByTreeId(@Param("treeId") Long treeId);

    @Select("SELECT " + COLUMNS + " FROM knowledge_node WHERE id = #{id}")
    KnowledgeNodeRecord findById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM knowledge_node WHERE tree_id = #{treeId} AND node_type = #{nodeType}")
    int countByType(@Param("treeId") Long treeId, @Param("nodeType") String nodeType);
}
