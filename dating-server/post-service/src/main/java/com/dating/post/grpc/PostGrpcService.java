package com.dating.post.grpc;

import com.dating.post.constant.ErrorCode;
import com.dating.post.entity.PostComment;
import com.dating.post.exception.BizException;
import com.dating.post.interceptor.UserContext;
import com.dating.post.service.*;
import com.dating.ling.proto.post.*;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.List;

/**
 * post-service gRPC 服务端实现，9 个 RPC。
 * 只做参数组装 + 调 service 层，不含业务逻辑。
 * user_id 由 GrpcUserInterceptor 从 Metadata x-user-id 注入 Context，通过 UserContext.currentUserId() 读取。
 * 业务异常统一 gRPC 状态 OK + BaseResponse.code 非零返回，不对 App 抛 gRPC error status。
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class PostGrpcService extends PostServiceGrpc.PostServiceImplBase {

    private final PostWriteService postWriteService;
    private final PostReadService  postReadService;
    private final LikeService      likeService;
    private final CommentService   commentService;
    private final FeedService      feedService;

    // ── CreatePost ────────────────────────────────────────────
    @Override
    public void createPost(CreatePostRequest req, StreamObserver<CreatePostResponse> resp) {
        try {
            long userId = requireUserId();
            long postId = postWriteService.createPost(userId, req.getContent(), req.getImageKeysList());
            reply(resp, CreatePostResponse.newBuilder().setBase(ok()).setPostId(postId).build());
        } catch (BizException e) {
            reply(resp, CreatePostResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("createPost error", e);
            reply(resp, CreatePostResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── GetPostDetail ─────────────────────────────────────────
    @Override
    public void getPostDetail(GetPostDetailRequest req, StreamObserver<GetPostDetailResponse> resp) {
        try {
            PostReadService.PostDetail detail = postReadService.getPostDetail(req.getPostId());
            reply(resp, GetPostDetailResponse.newBuilder().setBase(ok()).setPost(toProto(detail)).build());
        } catch (BizException e) {
            reply(resp, GetPostDetailResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getPostDetail error", e);
            reply(resp, GetPostDetailResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── ListUserPosts ─────────────────────────────────────────
    @Override
    public void listUserPosts(ListUserPostsRequest req, StreamObserver<ListUserPostsResponse> resp) {
        try {
            int pageSize = req.getPageSize() > 0 ? req.getPageSize() : 10;
            List<PostReadService.PostDetail> items =
                    postReadService.listUserPosts(req.getUserId(), req.getCursor(), pageSize);
            boolean hasMore    = items.size() == pageSize;
            long    nextCursor = hasMore ? items.get(items.size() - 1).getPostId() : 0L;
            ListUserPostsResponse.Builder b = ListUserPostsResponse.newBuilder()
                    .setBase(ok()).setNextCursor(nextCursor).setHasMore(hasMore);
            items.forEach(d -> b.addItems(toProto(d)));
            reply(resp, b.build());
        } catch (BizException e) {
            reply(resp, ListUserPostsResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("listUserPosts error", e);
            reply(resp, ListUserPostsResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── ActionLike ────────────────────────────────────────────
    @Override
    public void actionLike(ActionLikeRequest req, StreamObserver<ActionLikeResponse> resp) {
        try {
            long userId = requireUserId();
            likeService.actionLike(userId, req.getPostId(), req.getAction() == LikeAction.LIKE);
            reply(resp, ActionLikeResponse.newBuilder().setBase(ok()).build());
        } catch (BizException e) {
            reply(resp, ActionLikeResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("actionLike error", e);
            reply(resp, ActionLikeResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── CreateComment ─────────────────────────────────────────
    @Override
    public void createComment(CreateCommentRequest req, StreamObserver<CreateCommentResponse> resp) {
        try {
            long userId    = requireUserId();
            long commentId = commentService.createComment(
                    userId, req.getPostId(), req.getContent(), req.getRootId(), req.getParentId());
            reply(resp, CreateCommentResponse.newBuilder().setBase(ok()).setCommentId(commentId).build());
        } catch (BizException e) {
            reply(resp, CreateCommentResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("createComment error", e);
            reply(resp, CreateCommentResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── ListComments ──────────────────────────────────────────
    @Override
    public void listComments(ListCommentsRequest req, StreamObserver<ListCommentsResponse> resp) {
        try {
            int pageSize = req.getPageSize() > 0 ? req.getPageSize() : 20;
            List<PostComment> comments = commentService.listComments(req.getPostId(), req.getCursor(), pageSize);
            boolean hasMore    = comments.size() == pageSize;
            long    nextCursor = hasMore ? comments.get(comments.size() - 1).getCommentId() : 0L;
            ListCommentsResponse.Builder b = ListCommentsResponse.newBuilder()
                    .setBase(ok()).setNextCursor(nextCursor).setHasMore(hasMore);
            comments.forEach(c -> b.addComments(toProto(c)));
            reply(resp, b.build());
        } catch (BizException e) {
            reply(resp, ListCommentsResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("listComments error", e);
            reply(resp, ListCommentsResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── DeleteComment ─────────────────────────────────────────
    @Override
    public void deleteComment(DeleteCommentRequest req, StreamObserver<DeleteCommentResponse> resp) {
        try {
            long userId = requireUserId();
            commentService.deleteComment(req.getCommentId(), userId);
            reply(resp, DeleteCommentResponse.newBuilder().setBase(ok()).build());
        } catch (BizException e) {
            reply(resp, DeleteCommentResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("deleteComment error", e);
            reply(resp, DeleteCommentResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── DeletePost ────────────────────────────────────────────
    @Override
    public void deletePost(DeletePostRequest req, StreamObserver<DeletePostResponse> resp) {
        try {
            long userId = requireUserId();
            postWriteService.deletePost(req.getPostId(), userId);
            reply(resp, DeletePostResponse.newBuilder().setBase(ok()).build());
        } catch (BizException e) {
            reply(resp, DeletePostResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("deletePost error", e);
            reply(resp, DeletePostResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── GetRecommendFeed ──────────────────────────────────────
    @Override
    public void getRecommendFeed(GetRecommendFeedRequest req, StreamObserver<GetRecommendFeedResponse> resp) {
        try {
            long userId   = requireUserId();
            int  pageSize = req.getPageSize() > 0 ? req.getPageSize() : 10;
            FeedService.FeedResult result = feedService.getRecommendFeed(userId, req.getCursor(), pageSize);
            GetRecommendFeedResponse.Builder b = GetRecommendFeedResponse.newBuilder()
                    .setBase(ok()).setNextCursor(result.nextCursor).setHasMore(result.hasMore);
            result.items.forEach(d -> b.addItems(toProto(d)));
            reply(resp, b.build());
        } catch (BizException e) {
            reply(resp, GetRecommendFeedResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getRecommendFeed error", e);
            reply(resp, GetRecommendFeedResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── 工具方法 ──────────────────────────────────────────────

    private long requireUserId() {
        Long id = UserContext.currentUserId();
        if (id == null || id <= 0) throw BizException.of(ErrorCode.PERMISSION_DENIED);
        return id;
    }

    private static <T> void reply(StreamObserver<T> obs, T value) {
        obs.onNext(value);
        obs.onCompleted();
    }

    private static BaseResponse ok() {
        return BaseResponse.newBuilder().setCode(ErrorCode.OK.getCode()).setMessage(ErrorCode.OK.getMessage()).build();
    }

    private static BaseResponse err(BizException e) {
        return BaseResponse.newBuilder().setCode(e.getCode()).setMessage(e.getMessage()).build();
    }

    private static BaseResponse internalErr() {
        return BaseResponse.newBuilder().setCode(ErrorCode.INTERNAL_ERROR.getCode()).setMessage(ErrorCode.INTERNAL_ERROR.getMessage()).build();
    }

    private static PostInfo toProto(PostReadService.PostDetail d) {
        return PostInfo.newBuilder()
                .setPostId(d.getPostId())
                .setUserId(d.getUserId())
                .setContent(d.getContent())
                .addAllImageKeys(d.getImageKeys() == null ? List.of() : d.getImageKeys())
                .setLikeCount(d.getLikeCount())
                .setCommentCount(d.getCommentCount())
                .setCreatedAt(d.getCreatedAt())
                .build();
    }

    private static CommentInfo toProto(PostComment c) {
        return CommentInfo.newBuilder()
                .setCommentId(c.getCommentId())
                .setPostId(c.getPostId())
                .setUserId(c.getUserId())
                .setContent(c.getContent())
                .setRootId(c.getRootId())
                .setParentId(c.getParentId())
                .setReplyToUserId(c.getReplyToUserId())
                .setCreatedAt(c.getCreatedAt() == null ? 0L : c.getCreatedAt().toEpochSecond())
                .build();
    }
}
