package com.pickong.savedplace.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.savedplace.adapter.in.web.request.AddSavedPlacePhotoRequest;
import com.pickong.savedplace.adapter.in.web.request.DeleteSavedPlacesRequest;
import com.pickong.savedplace.adapter.in.web.request.ReplaceSavedPlacePhotoRequest;
import com.pickong.savedplace.adapter.in.web.request.SaveSavedPlacesRequest;
import com.pickong.savedplace.adapter.in.web.request.UpdateSavedPlacesRequest;
import com.pickong.savedplace.adapter.in.web.response.SaveSavedPlacesResponse;
import com.pickong.savedplace.adapter.in.web.response.SavedPlacePhotoResponse;
import com.pickong.savedplace.adapter.in.web.response.SavedPlaceResponse;
import com.pickong.savedplace.application.dto.SaveSavedPlacesCommand;
import com.pickong.savedplace.application.dto.UpdateSavedPlacesCommand;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.savedplace.application.port.in.SavedPlacePhotoUseCase;
import com.pickong.savedplace.application.port.in.SavedPlaceQueryUseCase;
import com.pickong.savedplace.domain.SavedPlaceErrorCode;
import com.pickong.savedplace.domain.vo.VisitStatus;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 저장 장소(찜) API. 로그인이 필요하고 본인이 저장한 장소만 다룹니다.
 * 저장, 수정, 삭제는 여러 건을 한 번에 처리합니다 (backend_blueprint.md 4장 savedplace, 프론트 placeApi.ts와 같음).
 */
@RestController
@RequestMapping("/saved-places")
public class SavedPlaceController {

    private final SavedPlaceQueryUseCase savedPlaces;
    private final SavedPlaceCommandUseCase commands;
    private final SavedPlacePhotoUseCase photos;

    public SavedPlaceController(SavedPlaceQueryUseCase savedPlaces, SavedPlaceCommandUseCase commands,
                                SavedPlacePhotoUseCase photos) {
        this.savedPlaces = savedPlaces;
        this.commands = commands;
        this.photos = photos;
    }

    /** GET /api/v1/saved-places — 내 저장 장소 전체 (최근 저장순) */
    @GetMapping
    public List<SavedPlaceResponse> myList(@CurrentUser LoginUser user) {
        return savedPlaces.myList(user.userId()).stream()
                .map(item -> SavedPlaceResponse.from(item.savedPlace(), item.canSubmitPlace(), item.submissionStatus(),
                        item.submissionRejectReason()))
                .toList();
    }

    /** POST /api/v1/saved-places — 장소 여러 곳 저장. 이미 저장한 장소는 linkedPlaceIds로 돌려줍니다. */
    @PostMapping
    public SaveSavedPlacesResponse save(@CurrentUser LoginUser user,
                                        @RequestBody(required = false) SaveSavedPlacesRequest request) {
        SaveSavedPlacesRequest body = request == null ? new SaveSavedPlacesRequest(null, null, null) : request;
        rejectCollectionLink(body.collectionIds());
        SaveSavedPlacesRequest.Source source = body.source();
        SaveSavedPlacesCommand command = new SaveSavedPlacesCommand(
                user.userId(),
                placeIds(body.placeIds()),
                SourceTypes.fromApi(source == null ? null : source.type()),
                source == null ? null : source.refId(),
                source == null ? null : source.label());
        return SaveSavedPlacesResponse.from(commands.save(command));
    }

    /**
     * PATCH /api/v1/saved-places — 방문 상태 · 메모 수정. 바뀐 저장 장소를 돌려줍니다.
     * 메모: 생략하거나 null이면 그대로, 빈 문자열(공백만 포함)이면 지웁니다.
     */
    @PatchMapping
    public List<SavedPlaceResponse> update(@CurrentUser LoginUser user,
                                           @RequestBody(required = false) UpdateSavedPlacesRequest request) {
        if (request == null) {
            return List.of();
        }
        rejectCollectionLink(request.addCollectionIds(), request.setCollectionIds(), request.removeCollectionIds());
        UpdateSavedPlacesCommand command = new UpdateSavedPlacesCommand(
                user.userId(), savedPlaceIds(request.ids()), visitStatus(request.visitStatus()), request.memo());
        return commands.update(command).stream().map(SavedPlaceResponse::from).toList();
    }

    /** DELETE /api/v1/saved-places — 본문 {ids}의 저장 기록 삭제. 본인 것이 아닌 id는 건너뜁니다. */
    @DeleteMapping
    public ResponseEntity<Void> delete(@CurrentUser LoginUser user,
                                       @RequestBody(required = false) DeleteSavedPlacesRequest request) {
        commands.delete(user.userId(), savedPlaceIds(request == null ? null : request.ids()));
        return ResponseEntity.noContent().build();
    }

    /**
     * POST /api/v1/saved-places/{savedPlaceId}/photos — 내 저장 장소에 사진을 붙이고 201로 붙인 사진을 돌려줍니다 (#292).
     * 본문 {@code {"mediaId":123}}. SYSTEM 장소도 기본 사진과 별개로 내 사진을 둘 수 있습니다. 지금은 장소당 1장입니다.
     * <ul>
     *   <li>400 INVALID_INPUT — mediaId가 없거나 양수가 아님</li>
     *   <li>404 SAVED_PLACE_NOT_FOUND — 없거나 남의 저장 장소</li>
     *   <li>404 MEDIA_NOT_FOUND · 400 MEDIA_NOT_UPLOADED · 400 MEDIA_PURPOSE_MISMATCH · 409 MEDIA_UPLOAD_FAILED — 사진 확인</li>
     *   <li>409 SAVED_PLACE_PHOTO_LIMIT — 이미 사진이 있음 (바꾸려면 PUT …/photos/{photoId})</li>
     *   <li>409 PHOTO_ALREADY_ATTACHED — 이미 다른 저장 장소에 붙은 사진</li>
     * </ul>
     */
    @PostMapping("/{savedPlaceId}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    public SavedPlacePhotoResponse addPhoto(@CurrentUser LoginUser user, @PathVariable String savedPlaceId,
                                            @Valid @RequestBody AddSavedPlacePhotoRequest request) {
        return SavedPlacePhotoResponse.from(photos.addPhoto(user.userId(), savedPlaceId(savedPlaceId), request.mediaId()));
    }

    /**
     * DELETE /api/v1/saved-places/{savedPlaceId}/photos/{photoId} — 내 저장 장소의 사진을 지우고 204 (#293).
     * 연결과 함께 사진 기록 · 저장소 파일까지 지웁니다. 사진을 바꾸려면 PUT …/photos/{photoId}를 씁니다.
     * <ul>
     *   <li>404 SAVED_PLACE_NOT_FOUND — 없거나 남의 저장 장소</li>
     *   <li>404 SAVED_PLACE_PHOTO_NOT_FOUND — 없거나 이 저장 장소의 사진이 아님</li>
     * </ul>
     */
    @DeleteMapping("/{savedPlaceId}/photos/{photoId}")
    public ResponseEntity<Void> removePhoto(@CurrentUser LoginUser user, @PathVariable String savedPlaceId,
                                            @PathVariable String photoId) {
        photos.removePhoto(user.userId(), savedPlaceId(savedPlaceId), photoId(photoId));
        return ResponseEntity.noContent().build();
    }

    /**
     * PUT /api/v1/saved-places/{savedPlaceId}/photos/{photoId} — 내 저장 장소의 사진을 새 사진으로 바꾸고 200으로 바꾼 사진을 돌려줍니다.
     * 본문 {@code {"mediaId":456}}. 한 트랜잭션이라 실패하면 기존 사진이 그대로 남고, 성공하면 기존 사진 기록 · 파일을 지웁니다.
     * 사진 id는 그대로이고 url · createdAt이 바뀝니다.
     * <ul>
     *   <li>400 INVALID_INPUT — mediaId가 없거나 양수가 아님</li>
     *   <li>404 SAVED_PLACE_NOT_FOUND — 없거나 남의 저장 장소</li>
     *   <li>404 SAVED_PLACE_PHOTO_NOT_FOUND — 없거나 이 저장 장소의 사진이 아님</li>
     *   <li>404 MEDIA_NOT_FOUND · 400 MEDIA_NOT_UPLOADED · 400 MEDIA_PURPOSE_MISMATCH · 409 MEDIA_UPLOAD_FAILED — 새 사진 확인</li>
     *   <li>409 PHOTO_ALREADY_ATTACHED — 이미 어딘가에 붙은 사진 (지금 사진과 같은 사진 포함)</li>
     * </ul>
     */
    @PutMapping("/{savedPlaceId}/photos/{photoId}")
    public SavedPlacePhotoResponse replacePhoto(@CurrentUser LoginUser user, @PathVariable String savedPlaceId,
                                                @PathVariable String photoId,
                                                @Valid @RequestBody ReplaceSavedPlacePhotoRequest request) {
        return SavedPlacePhotoResponse.from(photos.replacePhoto(user.userId(), savedPlaceId(savedPlaceId), photoId(photoId),
                request.mediaId()));
    }

    /** 사진 id. 숫자가 아니면 그런 사진은 없으므로 404입니다. */
    private static long photoId(String value) {
        String id = value == null ? "" : value.strip();
        if (!id.matches("\\d{1,18}")) {
            throw new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_PHOTO_NOT_FOUND);
        }
        return Long.parseLong(id);
    }

    /** 저장 장소 id. 숫자가 아니면 본인 것이 될 수 없으므로 없는 저장 장소와 같은 404입니다. */
    private static long savedPlaceId(String value) {
        String id = value == null ? "" : value.strip();
        if (!id.matches("\\d{1,18}")) {
            throw new BusinessException(SavedPlaceErrorCode.SAVED_PLACE_NOT_FOUND);
        }
        return Long.parseLong(id);
    }

    /**
     * 컬렉션에 담기는 아직 구현하지 않았습니다 (8.1 #13). 받고 무시하면 성공처럼 보이므로 값이 있으면 거절합니다.
     * 프론트는 컬렉션을 고르지 않아도 {@code collectionIds: []}를 보내므로 빈 목록은 받습니다.
     */
    @SafeVarargs
    private static void rejectCollectionLink(List<String>... collectionIds) {
        for (List<String> ids : collectionIds) {
            if (ids != null && !ids.isEmpty()) {
                throw new BusinessException(SavedPlaceErrorCode.COLLECTION_LINK_NOT_SUPPORTED);
            }
        }
    }

    /** 장소 공개 id. UUID가 아니면 그런 장소가 없는 것이므로 404입니다. */
    private static List<UUID> placeIds(List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        try {
            return ids.stream().filter(Objects::nonNull).map(id -> UUID.fromString(id.strip())).toList();
        } catch (IllegalArgumentException notUuid) {
            throw new BusinessException(SavedPlaceErrorCode.PLACE_NOT_FOUND);
        }
    }

    /** 저장 장소 id. 숫자가 아니면 본인 것이 될 수 없으므로 건너뜁니다 (없는 id와 같음). */
    private static List<Long> savedPlaceIds(List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream().filter(Objects::nonNull).map(String::strip).filter(id -> id.matches("\\d{1,18}"))
                .map(Long::valueOf).toList();
    }

    private static VisitStatus visitStatus(String value) {
        if (value == null) {
            return null;
        }
        try {
            return VisitStatus.valueOf(value.strip());
        } catch (IllegalArgumentException unknown) {
            throw new BusinessException(SavedPlaceErrorCode.INVALID_VISIT_STATUS);
        }
    }
}
