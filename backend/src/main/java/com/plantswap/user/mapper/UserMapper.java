package com.plantswap.user.mapper;

import com.plantswap.area.mapper.MasterDataMapper;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.User;
import com.plantswap.user.dto.MeResponse;
import com.plantswap.user.dto.PublicProfileResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.beans.factory.annotation.Autowired;

@Mapper(uses = MasterDataMapper.class)
public abstract class UserMapper {

    @Autowired // MapStruct abstract mappers only support field/setter injection
    protected StorageService storage;

    @Mapping(target = "avatarUrl", expression = "java(storage.publicUrl(user.getAvatarKey()))")
    public abstract MeResponse toMe(User user);

    @Mapping(target = "avatarUrl", expression = "java(storage.publicUrl(user.getAvatarKey()))")
    @Mapping(target = "memberSince", source = "user.createdAt")
    @Mapping(target = "stats", source = "stats")
    public abstract PublicProfileResponse toPublic(User user, PublicProfileResponse.Stats stats);
}
