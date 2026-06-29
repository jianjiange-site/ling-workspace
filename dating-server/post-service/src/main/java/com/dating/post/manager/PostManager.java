package com.dating.post.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.post.constant.PostStatus;
import com.dating.post.entity.Post;
import com.dating.post.entity.PostImage;
import com.dating.post.entity.PostStat;
import com.dating.post.mapper.PostImageMapper;
import com.dating.post.mapper.PostMapper;
import com.dating.post.mapper.PostStatMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PostManager {

    private final PostMapper      postMapper;
    private final PostImageMapper postImageMapper;
    private final PostStatMapper  postStatMapper;

    /** 发帖事务：posts + post_images + post_stats 三表原子写入 */
    @Transactional(rollbackFor = Exception.class)
    public void createPost(Post post, List<PostImage> images) {
        postMapper.insert(post);
        images.forEach(postImageMapper::insert);
        PostStat stat = new PostStat();
        stat.setPostId(post.getPostId());
        stat.setLikeCount(0);
        stat.setCommentCount(0);
        postStatMapper.insert(stat);
    }

    public Post getByPostId(long postId) {
        return postMapper.selectOne(
                new LambdaQueryWrapper<Post>()
                        .eq(Post::getPostId, postId)
                        .eq(Post::getDeleted, 0));
    }

    public List<Post> listByUserId(long userId, long cursor, int pageSize) {
        LambdaQueryWrapper<Post> wrapper = new LambdaQueryWrapper<Post>()
                .eq(Post::getUserId, userId)
                .eq(Post::getDeleted, 0)
                .eq(Post::getStatus, PostStatus.NORMAL.getCode())
                .orderByDesc(Post::getPostId);
        if (cursor > 0) {
            wrapper.lt(Post::getPostId, cursor);
        }
        wrapper.last("LIMIT " + pageSize);
        return postMapper.selectList(wrapper);
    }

    public List<Post> listRecentPosts(int days) {
        return postMapper.selectList(
                new LambdaQueryWrapper<Post>()
                        .eq(Post::getDeleted, 0)
                        .eq(Post::getStatus, PostStatus.NORMAL.getCode())
                        .apply("created_at >= NOW() - INTERVAL '" + days + " days'"));
    }

    public List<PostImage> getImagesByPostId(long postId) {
        return postImageMapper.selectList(
                new LambdaQueryWrapper<PostImage>()
                        .eq(PostImage::getPostId, postId)
                        .orderByAsc(PostImage::getSortOrder));
    }

    @Transactional(rollbackFor = Exception.class)
    public void softDeletePost(long postId) {
        Post upd = new Post();
        upd.setDeleted(1);
        postMapper.update(upd,
                new LambdaQueryWrapper<Post>().eq(Post::getPostId, postId));
    }
}
