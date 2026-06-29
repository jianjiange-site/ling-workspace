package com.dating.post.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.post.entity.PostComment;
import com.dating.post.mapper.PostCommentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PostCommentManager {

    private final PostCommentMapper commentMapper;

    public void insert(PostComment comment) {
        commentMapper.insert(comment);
    }

    public PostComment getByCommentId(long commentId) {
        return commentMapper.selectOne(
                new LambdaQueryWrapper<PostComment>()
                        .eq(PostComment::getCommentId, commentId)
                        .eq(PostComment::getDeleted, 0));
    }

    /** 评论冷路回源 DB：从 cursor commentId 往前翻页 */
    public List<PostComment> listByPostId(long postId, long cursor, int pageSize) {
        LambdaQueryWrapper<PostComment> wrapper = new LambdaQueryWrapper<PostComment>()
                .eq(PostComment::getPostId, postId)
                .eq(PostComment::getRootId, 0L)
                .eq(PostComment::getDeleted, 0)
                .orderByDesc(PostComment::getCreatedAt);
        if (cursor > 0) {
            wrapper.lt(PostComment::getCommentId, cursor);
        }
        wrapper.last("LIMIT " + pageSize);
        return commentMapper.selectList(wrapper);
    }

    public void softDelete(long commentId) {
        PostComment upd = new PostComment();
        upd.setDeleted(1);
        commentMapper.update(upd,
                new LambdaQueryWrapper<PostComment>().eq(PostComment::getCommentId, commentId));
    }
}
