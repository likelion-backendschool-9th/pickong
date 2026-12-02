package com.pickong.conversation.adapter.out.persistence.query;

import com.pickong.conversation.application.dto.ConversationPartner;
import com.pickong.conversation.application.dto.ConversationSummaryResult;
import com.pickong.conversation.application.dto.GroupMemberResult;
import com.pickong.conversation.application.dto.MessageResult;
import com.pickong.conversation.application.dto.PostViewers;
import com.pickong.conversation.application.dto.ReadPosition;
import com.pickong.conversation.application.dto.SentMessage;
import com.pickong.conversation.application.dto.SharedPlace;
import com.pickong.conversation.application.dto.SharedPost;
import com.pickong.conversation.application.port.out.ConversationQueryPort;
import com.pickong.conversation.domain.vo.AttachmentType;
import com.pickong.conversation.domain.vo.ConversationType;
import com.pickong.conversation.domain.vo.MessageType;
import com.pickong.conversation.domain.vo.SystemEvent;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 대화 목록 · 상세 · 메시지 내역 · 안 읽은 수를 읽습니다. 상대 · 참여자 · 보낸 사람은 users(user), 장소 첨부 카드는
 * places(place), 게시물 첨부 카드는 feeds · feed_photos(feed) · media_files(media) · follows(social)를 읽기만 하고,
 * 다른 모듈의 저장소와 엔티티는 주입하지 않습니다 (blueprint 6.1 조회용 JOIN 예외).
 * <p>
 * "볼 수 있는 메시지" = 지우지 않았고(deleted_at IS NULL), 1:1이면 내 참여 시각(joined_at) 이후(그룹은 처음부터).
 * 안 읽은 메시지 = 그중 다른 사람이 보낸 글(TEXT, 안내 메시지 제외)이고 내 마지막 읽은 메시지보다 뒤에 있는 것.
 */
@Component
public class ConversationQueryAdapter implements ConversationQueryPort {

    /** 보는 사람(%1$s)에게 숨긴 메시지(V40, 보낼 때 차단 사이였음 · 1:1과 그룹, #256)는 뺌. 보낼 때 남기므로 차단을 풀어도 그대로 */
    private static final String NOT_HIDDEN_FOR =
            "NOT EXISTS (SELECT 1 FROM message_hidden_users h WHERE h.message_id = m.id AND h.user_id = %1$s)";

    /** 1:1은 참여 시각 이후, 그룹은 처음부터, 나에게 숨긴 메시지는 빼고 (메시지 별칭 m, 보는 사람 me 기준) */
    private static final String VISIBLE = "m.deleted_at IS NULL AND (c.type = 'GROUP' OR m.created_at >= me.joined_at) AND "
            + NOT_HIDDEN_FOR.formatted("me.user_id");

    /**
     * 장소 첨부 카드로 보여 줄 장소: 지워지지 않은 공개 장소만 (#236). 대화방 모두에게 같은 카드가 보이도록 보는 사람에 따라
     * 다르게 하지 않습니다(비공개로 바뀐 자기 장소도 '찾을 수 없는 장소'). 장소가 지워지면 attachment_place_id가 null(SET NULL)
     */
    private static final String SHAREABLE_PLACE = "%1$s.deleted_at IS NULL AND %1$s.visibility = 'PUBLIC'";

    /** 장소 카드 컬럼 (별칭 p_). LEFT JOIN places 뒤에 씁니다 */
    private static final String PLACE_COLUMNS = """
            %1$s.public_id AS p_public_id, %1$s.name AS p_name, %1$s.address AS p_address, %1$s.region AS p_region,
                   ST_Y(%1$s.location::geometry) AS p_lat, ST_X(%1$s.location::geometry) AS p_lng,
                   %1$s.category AS p_category, %1$s.source_type AS p_source_type, %1$s.visibility AS p_visibility,
                   %1$s.description AS p_description, %1$s.image_url AS p_image""";

    /**
     * 보는 사람(%2$s)과 게시물(%1$s) 작성자가 차단 사이인지 (차단 효과는 양방향, Visibility.allows의 BLOCKED).
     * 작성자 본인이면 차단과 관계없으므로 false
     */
    private static final String POST_BLOCKED = """
            (%1$s.user_id <> %2$s AND EXISTS (SELECT 1 FROM user_blocks ub
                WHERE (ub.blocker_id = %2$s AND ub.blocked_id = %1$s.user_id)
                   OR (ub.blocker_id = %1$s.user_id AND ub.blocked_id = %2$s)))""";

    /**
     * 보는 사람(%2$s)이 게시물(%1$s)을 볼 수 있는지 (#241). 게시물 상세와 같은 기준(Feed.ensureReadable · Visibility.allows):
     * 지우지 않았고, 작성자 본인이거나(숨김 · 나만 보기도 봄), 차단 사이가 아니고(%3$s) 숨김이 아니면서 전체 공개이거나
     * 팔로워 공개이고 작성자를 팔로우함. <b>게시물 공개 규칙이 바뀌면 이 SQL도 함께 고칩니다.</b>
     */
    private static final String POST_READABLE = """
            (%1$s.deleted_at IS NULL AND (%1$s.user_id = %2$s OR (NOT %3$s AND %1$s.hidden_at IS NULL
                AND (%1$s.visibility = 'PUBLIC'
                    OR (%1$s.visibility = 'FOLLOWERS' AND EXISTS (SELECT 1 FROM follows fw
                        WHERE fw.follower_id = %2$s AND fw.followee_id = %1$s.user_id))))))""";

    /**
     * 게시물(%1$s)을 보는 사람(%2$s) 기준의 판단을 한 번만 계산하는 LATERAL. 별칭 %3$s에 blocked · readable이 생기고,
     * 게시물이 없으면(첨부가 아님 · 실제 삭제) 행이 없어 둘 다 null
     */
    private static String postAccess(String feed, String viewer, String alias) {
        return """
                LEFT JOIN LATERAL (
                     SELECT b.blocked, %s AS readable
                       FROM (SELECT %s AS blocked) b
                      WHERE %s.id IS NOT NULL) %s ON TRUE""".formatted(
                POST_READABLE.formatted(feed, viewer, "b.blocked"), POST_BLOCKED.formatted(feed, viewer), feed, alias);
    }

    /** 첨부 게시물 · 작성자 · 보는 사람 기준 판단을 붙이는 JOIN */
    private static String postJoins(String attachment, String feed, String author, String viewer, String access) {
        return "LEFT JOIN feeds %1$s ON %1$s.id = %2$s.attachment_feed_id\n LEFT JOIN users %3$s ON %3$s.id = %1$s.user_id\n "
                .formatted(feed, attachment, author) + postAccess(feed, viewer, access);
    }

    /**
     * 게시물 카드 컬럼 (별칭 f_). 작성자(%2$s)는 게시물을 볼 수 없어도 보여 주지만 차단 사이면 뺍니다(Java에서).
     * 첫 사진 · 첫 줄은 볼 수 있을 때만(%3$s.readable). 첫 사진은 게시물 화면과 같이 확인이 끝난 사진이 있는지만 보고,
     * 주소는 게시물 대표 사진 주소(/feeds/{id}/cover, 302 → 서명 주소)를 씀. 게시물 사진은 비공개 저장소라 공개 주소가 없음(#231)
     * 첫 줄은 화면에 한 줄만 보여 주므로 본문의 첫 줄을 100자까지만 (본문 전체를 메시지마다 싣지 않음)
     */
    private static final String POST_COLUMNS = """
            %1$s.id AS f_id, %1$s.public_id::text AS f_public_id, %2$s.public_id AS fa_public_id, %2$s.username AS fa_username, %2$s.display_name AS fa_name,
                   %2$s.profile_image_url AS fa_image, %3$s.readable AS f_readable, %3$s.blocked AS f_blocked,
                   CASE WHEN %3$s.readable THEN LEFT(split_part(COALESCE(%1$s.content,
                       -- 본문 나누기로 게시물 본문을 비웠으면 항목 순서상 첫 사진 본문 · 포스트잇 글 (#308)
                       (SELECT t.body FROM (SELECT fph.sort_order, fph.caption AS body FROM feed_photos fph
                                             WHERE fph.feed_id = %1$s.id AND btrim(fph.caption) <> ''
                                            UNION ALL
                                            SELECT fn.sort_order, fn.content FROM feed_notes fn WHERE fn.feed_id = %1$s.id) t
                         ORDER BY t.sort_order LIMIT 1), ''), chr(10), 1), 100) END AS f_excerpt,
                   %3$s.readable AND EXISTS (SELECT 1 FROM feed_photos fp JOIN media_files mf ON mf.id = fp.media_file_id
                                         WHERE fp.feed_id = %1$s.id AND mf.status IN ('UPLOADED', 'PROCESSED')
                                           AND mf.storage_key IS NOT NULL) AS f_has_photo""";

    /** 참여 중인 대화방 + 마지막 메시지 + 안 읽은 수. 참여자는 따로 읽어 붙입니다. 뒤에 조건과 정렬을 붙여 씁니다. */
    private static final String SELECT_SUMMARY = """
            SELECT c.id, c.type, c.title, c.image_media_id, c.created_at AS conversation_created_at, me.joined_at, me.muted,
                   lm.id AS m_id, lm.sender_id AS m_sender_id, lm.type AS m_type, lm.content AS m_content,
                   CAST(lm.system_payload AS TEXT) AS m_system, lm.created_at AS m_created_at,
                   lm.attachment_type AS m_attachment,
                   %s,
                   %s,
                   ls.public_id AS s_public_id, ls.username AS s_username, ls.display_name AS s_name,
                   ls.profile_image_url AS s_image,
                   (SELECT count(*)
                      FROM messages m
                     WHERE m.conversation_id = c.id
                       AND %s
                       AND m.type = 'TEXT'
                       AND m.sender_id <> me.user_id
                       AND m.id > COALESCE(me.last_read_message_id, 0)) AS unread_count
              FROM conversation_members me
              JOIN conversations c ON c.id = me.conversation_id
              LEFT JOIN LATERAL (
                   SELECT m.id, m.sender_id, m.type, m.content, m.system_payload, m.created_at, m.attachment_type,
                          m.attachment_place_id, m.attachment_feed_id
                     FROM messages m
                    WHERE m.conversation_id = c.id
                      AND %s
                    ORDER BY m.id DESC
                    LIMIT 1) lm ON TRUE
              LEFT JOIN users ls ON ls.id = lm.sender_id
              LEFT JOIN places lp ON lp.id = lm.attachment_place_id AND %s
              %s
             WHERE me.user_id = :userId
               AND me.left_at IS NULL
            """.formatted(PLACE_COLUMNS.formatted("lp"), POST_COLUMNS.formatted("lf", "lfa", "lfr"), VISIBLE, VISIBLE,
            SHAREABLE_PLACE.formatted("lp"), postJoins("lm", "lf", "lfa", "me.user_id", "lfr"));

    /**
     * 대화방들의 참여자 (나간 사람 포함, 들어온 순). 1:1 상대는 나갔어도 보여 주고, 그룹은 참여 중인 사람만 씁니다.
     * blocked_by_viewer: 보는 사람이 이 참여자를 차단했는지 (1:1 입력창 대신 차단 해제 안내, #256. 반대 방향은 알리지 않음)
     */
    private static final String SELECT_MEMBERS = """
            SELECT cm.conversation_id, cm.user_id, cm.left_at, cm.last_read_message_id,
                   u.public_id, u.username, u.display_name, u.profile_image_url,
                   EXISTS (SELECT 1 FROM user_blocks ub
                            WHERE ub.blocker_id = :viewerId AND ub.blocked_id = cm.user_id) AS blocked_by_viewer
              FROM conversation_members cm
              JOIN users u ON u.id = cm.user_id
             WHERE cm.conversation_id IN (:conversationIds)
             ORDER BY cm.conversation_id, cm.id
            """;

    private static final String COUNT_UNREAD = """
            SELECT count(*)
              FROM conversation_members me
              JOIN conversations c ON c.id = me.conversation_id
              JOIN messages m ON m.conversation_id = me.conversation_id
             WHERE me.user_id = :userId
               AND me.left_at IS NULL
               AND %s
               AND m.type = 'TEXT'
               AND m.sender_id <> me.user_id
               AND m.id > COALESCE(me.last_read_message_id, 0)
            """.formatted(VISIBLE);

    /** 게시물 카드를 볼 사람: 내역은 조회한 회원(:viewerId), 실시간 전달용(viewerId 없음)은 보낸 사람 */
    private static final String MESSAGE_VIEWER = "COALESCE(CAST(:viewerId AS BIGINT), m.sender_id)";

    private static final String SELECT_MESSAGES = """
            SELECT m.id AS m_id, m.conversation_id, m.sender_id AS m_sender_id, m.type AS m_type, m.content AS m_content,
                   CAST(m.system_payload AS TEXT) AS m_system, m.created_at AS m_created_at, m.client_message_id,
                   m.attachment_type AS m_attachment,
                   %s,
                   %s,
                   s.public_id AS s_public_id, s.username AS s_username, s.display_name AS s_name,
                   s.profile_image_url AS s_image
              FROM messages m
              JOIN users s ON s.id = m.sender_id
              LEFT JOIN places mp ON mp.id = m.attachment_place_id AND %s
              %s
            """.formatted(PLACE_COLUMNS.formatted("mp"), POST_COLUMNS.formatted("mf2", "mfa", "mfr"),
            SHAREABLE_PLACE.formatted("mp"), postJoins("m", "mf2", "mfa", MESSAGE_VIEWER, "mfr"));

    /** 회원마다 게시물을 볼 수 있는지 · 작성자와 차단 사이인지 (실시간 전달용) */
    private static final String POST_VIEWERS = "SELECT u.id, pr.readable, pr.blocked FROM users u JOIN feeds pf ON pf.id = :feedId\n "
            + postAccess("pf", "u.id", "pr") + "\n WHERE u.id IN (:userIds)";

    private static final String SHAREABLE_PLACE_ID = "SELECT p.id FROM places p WHERE p.public_id = :publicId AND "
            + SHAREABLE_PLACE.formatted("p");

    private final NamedParameterJdbcTemplate jdbc;
    private final JsonMapper json;

    public ConversationQueryAdapter(NamedParameterJdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<ConversationSummaryResult> findSummaries(long userId) {
        String sql = SELECT_SUMMARY + " AND lm.id IS NOT NULL ORDER BY lm.id DESC";
        return withMembers(userId, jdbc.query(sql, new MapSqlParameterSource("userId", userId), (rs, n) -> row(rs, userId)));
    }

    @Override
    public Optional<ConversationSummaryResult> findSummary(long userId, long conversationId) {
        String sql = SELECT_SUMMARY + " AND c.id = :conversationId";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("conversationId", conversationId);
        return withMembers(userId, jdbc.query(sql, params, (rs, n) -> row(rs, userId))).stream().findFirst();
    }

    @Override
    public long countUnread(long userId) {
        Long count = jdbc.queryForObject(COUNT_UNREAD, new MapSqlParameterSource("userId", userId), Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public List<MessageResult> findMessagesBefore(long viewerId, long conversationId, OffsetDateTime visibleFrom,
                                                  Long beforeId, int limit) {
        // null 파라미터를 ":x IS NULL" 한 줄로 쓰면 PostgreSQL이 타입을 추론하지 못해 조건을 나눠 붙입니다.
        String sql = SELECT_MESSAGES + messageFilter(visibleFrom)
                + (beforeId == null ? "" : " AND m.id < :beforeId") + " ORDER BY m.id DESC LIMIT :limit";
        MapSqlParameterSource params = messageParams(conversationId, visibleFrom, limit).addValue("beforeId", beforeId)
                .addValue("viewerId", viewerId);
        return jdbc.query(sql, params, (rs, n) -> message(rs, rs.getLong("conversation_id"), viewerId));
    }

    @Override
    public List<MessageResult> findAttachmentMessagesBefore(long viewerId, long conversationId, OffsetDateTime visibleFrom,
                                                            AttachmentType attachment, Long beforeId, int limit) {
        // 장소는 카드를 보여 줄 수 있는 것만 (mp는 SHAREABLE 조건으로 붙어 지웠거나 비공개면 NULL)
        String only = attachment == AttachmentType.PLACE ? " AND m.attachment_type = 'PLACE' AND mp.id IS NOT NULL"
                : " AND m.attachment_type = :attachment";
        String sql = SELECT_MESSAGES + messageFilter(visibleFrom) + only
                + (beforeId == null ? "" : " AND m.id < :beforeId") + " ORDER BY m.id DESC LIMIT :limit";
        MapSqlParameterSource params = messageParams(conversationId, visibleFrom, limit).addValue("beforeId", beforeId)
                .addValue("viewerId", viewerId).addValue("attachment", attachment.name());
        return jdbc.query(sql, params, (rs, n) -> message(rs, rs.getLong("conversation_id"), viewerId));
    }

    @Override
    public List<MessageResult> findMessagesAfter(long viewerId, long conversationId, OffsetDateTime visibleFrom,
                                                 long afterId, int limit) {
        String sql = SELECT_MESSAGES + messageFilter(visibleFrom) + " AND m.id > :afterId ORDER BY m.id ASC LIMIT :limit";
        MapSqlParameterSource params = messageParams(conversationId, visibleFrom, limit).addValue("afterId", afterId)
                .addValue("viewerId", viewerId);
        return jdbc.query(sql, params, (rs, n) -> message(rs, rs.getLong("conversation_id"), viewerId));
    }

    @Override
    public Optional<Long> findImageMediaId(long viewerId, long conversationId, long messageId, OffsetDateTime visibleFrom) {
        String sql = "SELECT m.attachment_media_id FROM messages m" + messageFilter(visibleFrom)
                + " AND m.id = :messageId AND m.attachment_type = 'IMAGE'";
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("conversationId", conversationId)
                .addValue("visibleFrom", visibleFrom)
                .addValue("messageId", messageId)
                .addValue("viewerId", viewerId);
        return jdbc.queryForList(sql, params, Long.class).stream().findFirst();
    }

    @Override
    public Optional<Long> findShareablePlaceId(UUID placePublicId) {
        return jdbc.queryForList(SHAREABLE_PLACE_ID, new MapSqlParameterSource("publicId", placePublicId), Long.class)
                .stream().findFirst();
    }

    @Override
    public PostViewers findPostViewers(long feedId, Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return PostViewers.NONE;
        }
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("feedId", feedId).addValue("userIds", userIds);
        Set<Long> readers = new HashSet<>();
        Set<Long> blocked = new HashSet<>();
        jdbc.query(POST_VIEWERS, params, rs -> {
            if (rs.getBoolean("readable")) {
                readers.add(rs.getLong("id"));
            }
            if (rs.getBoolean("blocked")) {
                blocked.add(rs.getLong("id"));
            }
        });
        return new PostViewers(readers, blocked);
    }

    @Override
    public Optional<SentMessage> findSentMessage(long messageId) {
        String sql = SELECT_MESSAGES + " WHERE m.id = :id";
        MapSqlParameterSource params = new MapSqlParameterSource("id", messageId).addValue("viewerId", null);
        return jdbc.query(sql, params, (rs, n) -> {
            long senderId = rs.getLong("m_sender_id");
            return new SentMessage(message(rs, rs.getLong("conversation_id"), senderId), senderId,
                    rs.getObject("client_message_id", UUID.class));
        }).stream().findFirst();
    }

    @Override
    public Optional<UUID> findUserPublicId(long userId) {
        return jdbc.queryForList("SELECT public_id FROM users WHERE id = :id", new MapSqlParameterSource("id", userId),
                UUID.class).stream().findFirst();
    }

    @Override
    public List<SystemEvent.Participant> findParticipants(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        Map<Long, SystemEvent.Participant> byId = new LinkedHashMap<>();
        jdbc.query("SELECT id, public_id, username FROM users WHERE id IN (:ids)", new MapSqlParameterSource("ids", userIds),
                rs -> {
                    byId.put(rs.getLong("id"),
                            new SystemEvent.Participant(rs.getObject("public_id", UUID.class), rs.getString("username")));
                });
        return userIds.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    // ---- 조립 ----

    /** 내역 · 사진 열기: 지우지 않았고, 1:1은 참여 시각 이후, 나에게 숨긴 메시지는 빼고 (:viewerId 기준) */
    private static String messageFilter(OffsetDateTime visibleFrom) {
        return " WHERE m.conversation_id = :conversationId AND m.deleted_at IS NULL"
                + (visibleFrom == null ? "" : " AND m.created_at >= :visibleFrom")
                + " AND " + NOT_HIDDEN_FOR.formatted("CAST(:viewerId AS BIGINT)");
    }

    private static MapSqlParameterSource messageParams(long conversationId, OffsetDateTime visibleFrom, int limit) {
        return new MapSqlParameterSource()
                .addValue("conversationId", conversationId)
                .addValue("visibleFrom", visibleFrom)
                .addValue("limit", limit);
    }

    /** 참여자를 한 번에 읽어 1:1 상대 · 그룹 참여자를 붙입니다. */
    private List<ConversationSummaryResult> withMembers(long viewerId, List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, List<MemberRow>> members = new LinkedHashMap<>();
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("conversationIds", rows.stream().map(Row::id).toList())
                .addValue("viewerId", viewerId);
        jdbc.query(SELECT_MEMBERS, params, rs -> {
            members.computeIfAbsent(rs.getLong("conversation_id"), k -> new ArrayList<>()).add(new MemberRow(
                    rs.getLong("user_id"),
                    rs.getObject("left_at") == null,
                    rs.getObject("last_read_message_id", Long.class),
                    new ConversationPartner(rs.getObject("public_id", UUID.class), rs.getString("username"),
                            rs.getString("display_name"), rs.getString("profile_image_url")),
                    rs.getBoolean("blocked_by_viewer")));
        });
        return rows.stream().map(row -> {
            List<MemberRow> all = members.getOrDefault(row.id(), List.of());
            boolean group = row.type() == ConversationType.GROUP;
            MemberRow partnerRow = group ? null : all.stream().filter(m -> m.userId() != viewerId).findFirst().orElse(null);
            ConversationPartner partner = partnerRow == null ? null : partnerRow.user();
            boolean blockedByMe = partnerRow != null && partnerRow.blockedByViewer();
            List<GroupMemberResult> groupMembers = group ? all.stream().filter(MemberRow::active)
                    .map(m -> new GroupMemberResult(m.user().publicId(), m.user().username(), m.user().name(),
                            m.user().profileImageUrl(), m.userId() == viewerId))
                    .toList() : List.of();
            int memberCount = group ? groupMembers.size() : 2;
            // 메시지별 안 읽은 사람 수 계산용. 그룹은 참여 중인 사람만 세고(나간 사람은 참여자 목록에서도 빠짐),
            // 1:1은 나간 상대도 partner로 계속 보이므로 넣습니다. 읽지 않고 나갔다면 내 메시지의 "1"이 그대로 남습니다.
            List<ReadPosition> readPositions = all.stream().filter(m -> !group || m.active())
                    .map(m -> new ReadPosition(m.user().publicId(), m.lastReadMessageId())).toList();
            return new ConversationSummaryResult(row.id(), row.type(), row.title(), row.imageMediaId(), partner, groupMembers,
                    memberCount,
                    row.lastMessage(), row.unreadCount(), readPositions, row.muted(), blockedByMe, row.createdAt(),
                    row.updatedAt());
        }).toList();
    }

    private Row row(ResultSet rs, long viewerId) throws SQLException {
        long id = rs.getLong("id");
        MessageResult last = rs.getObject("m_id") == null ? null : message(rs, id, viewerId);
        OffsetDateTime updatedAt = last != null ? last.createdAt() : rs.getObject("joined_at", OffsetDateTime.class);
        return new Row(id, ConversationType.valueOf(rs.getString("type")), rs.getString("title"),
                rs.getObject("image_media_id", Long.class), last,
                rs.getLong("unread_count"), rs.getBoolean("muted"),
                rs.getObject("conversation_created_at", OffsetDateTime.class), updatedAt);
    }

    /** m_ · s_ 별칭 컬럼에서 메시지 하나를 읽습니다. */
    private MessageResult message(ResultSet rs, long conversationId, long viewerId) throws SQLException {
        MessageType type = MessageType.valueOf(rs.getString("m_type"));
        String system = rs.getString("m_system");
        String attachment = rs.getString("m_attachment");
        return new MessageResult(
                rs.getLong("m_id"),
                conversationId,
                new ConversationPartner(rs.getObject("s_public_id", UUID.class), rs.getString("s_username"),
                        rs.getString("s_name"), rs.getString("s_image")),
                rs.getLong("m_sender_id") == viewerId,
                type,
                rs.getString("m_content"),
                system == null ? null : json.readValue(system, SystemEvent.class),
                rs.getObject("m_created_at", OffsetDateTime.class),
                attachment == null ? null : AttachmentType.valueOf(attachment),
                place(rs),
                post(rs));
    }

    /** f_ · fa_ 별칭 컬럼의 게시물 카드. 게시물 첨부가 아니거나 게시물이 실제로 지워졌으면(SET NULL) null */
    private static SharedPost post(ResultSet rs) throws SQLException {
        long feedId = rs.getLong("f_id");
        if (rs.wasNull()) {
            return null;
        }
        if (rs.getBoolean("f_blocked")) {
            return SharedPost.blocked(feedId, rs.getString("f_public_id"));
        }
        ConversationPartner author = new ConversationPartner(rs.getObject("fa_public_id", UUID.class),
                rs.getString("fa_username"), rs.getString("fa_name"), rs.getString("fa_image"));
        SharedPost.Preview preview = rs.getBoolean("f_readable")
                ? new SharedPost.Preview(rs.getBoolean("f_has_photo") ? SharedPost.coverPath(rs.getString("f_public_id")) : null,
                        rs.getString("f_excerpt"))
                : null;
        return new SharedPost(feedId, rs.getString("f_public_id"), author, preview);
    }

    /** p_ 별칭 컬럼의 장소 카드. 장소 첨부가 아니거나 보여 줄 수 없는 장소(지움 · 비공개)면 null */
    private static SharedPlace place(ResultSet rs) throws SQLException {
        UUID publicId = rs.getObject("p_public_id", UUID.class);
        if (publicId == null) {
            return null;
        }
        return new SharedPlace(publicId, rs.getString("p_name"), rs.getString("p_address"), rs.getString("p_region"),
                rs.getDouble("p_lat"), rs.getDouble("p_lng"), rs.getString("p_category"), rs.getString("p_source_type"),
                rs.getString("p_visibility"), rs.getString("p_description"), rs.getString("p_image"));
    }

    private record Row(long id, ConversationType type, String title, Long imageMediaId, MessageResult lastMessage,
                       long unreadCount,
                       boolean muted, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
    }

    private record MemberRow(long userId, boolean active, Long lastReadMessageId, ConversationPartner user,
                             boolean blockedByViewer) {
    }
}
