package com.pickong.feed.application.service;

import com.pickong.feed.application.dto.AdminMemberContent;
import com.pickong.feed.application.dto.AdminMemberContent.Comment;
import com.pickong.feed.application.dto.AdminMemberContent.Post;
import com.pickong.feed.application.port.in.AdminMemberContentQueryUseCase;
import com.pickong.feed.application.port.out.AdminMemberContentQueryPort;
import com.pickong.feed.application.port.out.AdminMemberContentQueryPort.CommentRow;
import com.pickong.feed.application.port.out.AdminMemberContentQueryPort.PostRow;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminMemberContentQueryService implements AdminMemberContentQueryUseCase {
    static final int LIMIT = 20;

    private final AdminMemberContentQueryPort content;
    private final MediaDownloadUseCase media;

    public AdminMemberContentQueryService(AdminMemberContentQueryPort content, MediaDownloadUseCase media) {
        this.content = content;
        this.media = media;
    }

    @Override
    public AdminMemberContent recentByAuthor(long userId) {
        List<PostRow> rows = content.findPosts(userId, LIMIT);
        List<String> keys = rows.stream().map(PostRow::storageKey).filter(Objects::nonNull).distinct().toList();
        Map<String, String> urls = media.feedPhotoUrls(keys);
        List<Post> posts = rows.stream().map(row -> new Post(row.id(), row.title(),
                row.storageKey() == null ? null : urls.get(row.storageKey()), row.createdAt(), row.hidden(), row.reportCount())).toList();
        List<Comment> comments = content.findComments(userId, LIMIT).stream()
                .map(row -> new Comment(row.id(), row.postId(), row.content(), row.createdAt(), row.hidden())).toList();
        return new AdminMemberContent(content.countPosts(userId), content.countComments(userId), posts, comments);
    }
}
