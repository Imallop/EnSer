package gal.usc.etse.es.motorhome.controller;

import gal.usc.etse.es.motorhome.model.dto.CommentResponse;
import gal.usc.etse.es.motorhome.service.CommentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Comments", description = "Comentarios de publicaciones")
@RestController
@RequestMapping("/publications/{id}/comments")
public class PublicationCommentController {
    private final CommentService comments;
    public PublicationCommentController(CommentService comments) { this.comments = comments; }
    @GetMapping
    public Page<CommentResponse> list(@PathVariable Long id, @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return comments.listByPublication(id, pageable);
    }
}
