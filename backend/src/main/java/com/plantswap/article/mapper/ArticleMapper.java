package com.plantswap.article.mapper;

import com.plantswap.area.mapper.MasterDataMapper;
import com.plantswap.article.domain.Article;
import com.plantswap.article.domain.Tag;
import com.plantswap.article.dto.ArticleDtos;
import com.plantswap.common.storage.StorageService;
import com.plantswap.user.domain.User;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.beans.factory.annotation.Autowired;

@Mapper(uses = MasterDataMapper.class, imports = List.class)
public abstract class ArticleMapper {

    @Autowired // MapStruct abstract mappers only support field/setter injection
    protected StorageService storage;

    @Mapping(target = "coverUrl", expression = "java(storage.publicUrl(article.getCoverKey()))")
    @Mapping(target = "warnings", expression = "java(List.of())")
    public abstract ArticleDtos.Detail toDetail(Article article);

    @Mapping(target = "coverUrl", expression = "java(storage.publicUrl(article.getCoverKey()))")
    public abstract ArticleDtos.Card toCard(Article article);

    public abstract List<ArticleDtos.Card> toCards(List<Article> articles);

    public abstract ArticleDtos.TagDto toTag(Tag tag);

    @Mapping(target = "avatarUrl", expression = "java(storage.publicUrl(author.getAvatarKey()))")
    public abstract ArticleDtos.Author toAuthor(User author);
}
