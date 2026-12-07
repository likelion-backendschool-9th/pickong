package com.pickong.savedplace.application.service;

import com.pickong.place.application.port.in.PlaceSubmissionUseCase;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.SavedPlaceQueryUseCase;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SavedPlaceQueryService implements SavedPlaceQueryUseCase {

    private final SavedPlaceQueryPort savedPlaces;
    private final SavedPlacePhotoUrls photoUrls;
    private final PlaceSubmissionUseCase submissions;

    public SavedPlaceQueryService(SavedPlaceQueryPort savedPlaces, SavedPlacePhotoUrls photoUrls,
                                  PlaceSubmissionUseCase submissions) {
        this.savedPlaces = savedPlaces;
        this.photoUrls = photoUrls;
        this.submissions = submissions;
    }

    @Override
    public List<ListItem> myList(long userId) {
        List<SavedPlaceResult> saved = photoUrls.sign(savedPlaces.findByUserId(userId));
        List<UUID> placeIds = saved.stream().map(row -> row.place().publicId()).toList();
        var eligible = submissions.findEligibleSourceIds(userId, placeIds);
        var statuses = submissions.findLatestSubmissionStatuses(userId, placeIds);
        return saved.stream()
                .map(row -> new ListItem(row, eligible.contains(row.place().publicId()), statuses.get(row.place().publicId())))
                .toList();
    }
}
