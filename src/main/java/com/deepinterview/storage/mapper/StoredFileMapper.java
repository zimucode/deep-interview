package com.deepinterview.storage.mapper;

import com.deepinterview.storage.domain.StoredFile;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface StoredFileMapper {

    @Select("SELECT id, user_id, purpose, original_name, storage_key, content_type, size_bytes, sha256, created_at "
            + "FROM stored_file WHERE storage_key = #{storageKey}")
    StoredFile findByStorageKey(String storageKey);

    @Select("SELECT id, user_id, purpose, original_name, storage_key, content_type, size_bytes, sha256, created_at "
            + "FROM stored_file WHERE id = #{id}")
    StoredFile findById(Long id);

    @Insert("INSERT INTO stored_file (user_id, purpose, original_name, storage_key, content_type, size_bytes, sha256) "
            + "VALUES (#{userId}, #{purpose}, #{originalName}, #{storageKey}, #{contentType}, #{sizeBytes}, #{sha256})")
    int insert(StoredFile file);

    @Delete("DELETE FROM stored_file WHERE storage_key = #{storageKey} AND user_id = #{userId}")
    int deleteByStorageKeyAndUserId(@Param("storageKey") String storageKey, @Param("userId") Long userId);
}
