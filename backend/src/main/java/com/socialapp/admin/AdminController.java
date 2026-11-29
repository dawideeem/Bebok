package com.socialapp.admin;

import com.socialapp.post.PostView;
import com.socialapp.auth.AuthService;
import com.socialapp.user.UserAccount;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;
    private final AuthService auth;

    public AdminController(AdminService admin, AuthService auth) {
        this.admin = admin;
        this.auth = auth;
    }

    @GetMapping("/users")
    public List<AdminUserView> users() {
        return admin.users();
    }

    @GetMapping("/posts")
    public List<PostView> posts() {
        return admin.posts();
    }

    @PutMapping("/users/{userId}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(
            @PathVariable Long userId,
            @Valid @RequestBody AdminPasswordResetRequest request,
            @AuthenticationPrincipal UserAccount administrator) {
        auth.resetPasswordByAdmin(administrator, userId, request.currentPassword(), request.newPassword());
    }

    @DeleteMapping("/users/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(
            @PathVariable Long userId,
            @AuthenticationPrincipal UserAccount administrator) throws IOException {
        admin.deleteUser(userId, administrator);
    }

    @DeleteMapping("/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePost(@PathVariable Long postId) throws IOException {
        admin.deletePost(postId);
    }
}
