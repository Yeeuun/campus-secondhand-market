package com.campusmarket.d;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class DController {
    private final Ports.ActorPort actors;
    private final ReviewService reviews;
    private final JdbcReviewRepository repository;
    private final ReportService reports;
    public DController(Ports.ActorPort actors,ReviewService reviews,JdbcReviewRepository repository,ReportService reports) {this.actors=actors;this.reviews=reviews;this.repository=repository;this.reports=reports;}
    @PostMapping("/reviews") @ResponseStatus(HttpStatus.CREATED)
    Domain.Envelope<Domain.Review> submitReview(@RequestBody Domain.ReviewInput input,HttpServletRequest req) { return Domain.Envelope.ok(reviews.submit(actors.requireUser(req),input)); }
    @GetMapping("/reviews")
    Domain.Envelope<Domain.Page<Domain.Review>> list(@RequestParam(required=false) Long itemId,@RequestParam(required=false) Long userId,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int pageSize) {return Domain.Envelope.ok(repository.list(itemId,userId,page,pageSize));}
    @GetMapping("/reviews/eligibility")
    Domain.Envelope<Domain.Eligibility> eligibility(@RequestParam long orderId,HttpServletRequest req) {return Domain.Envelope.ok(reviews.eligibility(actors.requireUser(req),orderId));}
    @PostMapping("/reports") @ResponseStatus(HttpStatus.CREATED)
    Domain.Envelope<Domain.Report> report(@RequestBody Domain.ReportInput input,HttpServletRequest req) {return Domain.Envelope.ok(reports.submit(actors.requireUser(req),input));}
}
