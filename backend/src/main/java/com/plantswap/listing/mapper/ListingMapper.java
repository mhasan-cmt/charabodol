package com.plantswap.listing.mapper;

import com.plantswap.area.mapper.MasterDataMapper;
import com.plantswap.common.storage.StorageService;
import com.plantswap.listing.domain.Listing;
import com.plantswap.listing.domain.ListingImage;
import com.plantswap.listing.dto.ListingCard;
import com.plantswap.listing.dto.ListingDetail;
import com.plantswap.user.domain.User;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.springframework.beans.factory.annotation.Autowired;

@Mapper(uses = MasterDataMapper.class, imports = List.class)
public abstract class ListingMapper {

    @Autowired // MapStruct abstract mappers only support field/setter injection
    protected StorageService storage;

    @Mapping(target = "coverThumbUrl", expression = "java(coverThumb(listing))")
    public abstract ListingCard toCard(Listing listing);

    public abstract List<ListingCard> toCards(List<Listing> listings);

    @Mapping(target = "warnings", expression = "java(List.of())")
    public abstract ListingDetail toDetail(Listing listing);

    @Mapping(target = "url", expression = "java(storage.publicUrl(image.getStorageKey()))")
    @Mapping(target = "thumbUrl", expression = "java(storage.publicUrl(image.getThumbKey()))")
    public abstract ListingDetail.Image toImage(ListingImage image);

    @Mapping(target = "avatarUrl", expression = "java(storage.publicUrl(owner.getAvatarKey()))")
    public abstract ListingDetail.Owner toOwner(User owner);

    protected String coverThumb(Listing listing) {
        return listing.getImages().isEmpty() ? null : storage.publicUrl(listing.getImages().getFirst().getThumbKey());
    }
}
