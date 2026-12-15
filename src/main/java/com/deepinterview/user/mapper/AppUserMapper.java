package com.deepinterview.user.mapper;

import com.deepinterview.user.domain.AppUser;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AppUserMapper {

    @Select("SELECT id, email, password_hash, display_name, bio, avatar_file_key, created_at, updated_at "
            + "FROM app_user WHERE email = #{email}")
    AppUser findByEmail(String email);

    @Select("SELECT id, email, password_hash, display_name, bio, avatar_file_key, created_at, updated_at "
            + "FROM app_user WHERE id = #{id}")
    AppUser findById(Long id);

    @Insert("INSERT INTO app_user (email, password_hash, display_name) "
            + "VALUES (#{email}, #{passwordHash}, #{displayName})")
    int insert(AppUser user);

    @Update("UPDATE app_user SET display_name = #{displayName}, bio = #{bio} WHERE id = #{id}")
    int updateProfile(AppUser user);

    @Update("UPDATE app_user SET avatar_file_key = #{avatarFileKey} WHERE id = #{id}")
    int updateAvatarFileKey(@Param("id") Long id, @Param("avatarFileKey") String avatarFileKey);
}
