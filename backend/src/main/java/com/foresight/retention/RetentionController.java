package com.foresight.retention;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.PageResult;
import com.foresight.security.Caller;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** 留存功能用户接口：测算历史、收藏、个人笔记、每日签到、干支历。身份只取自 JWT / 游客令牌。 */
@RestController
@RequestMapping("/api/v1")
public class RetentionController {
    private final HistoryService history;
    private final FavoriteService favorites;
    private final NoteService notes;
    private final CheckinService checkins;
    private final AlmanacService almanac;

    public RetentionController(HistoryService history, FavoriteService favorites, NoteService notes, CheckinService checkins, AlmanacService almanac) {
        this.history = history; this.favorites = favorites; this.notes = notes; this.checkins = checkins; this.almanac = almanac;
    }

    // 测算历史
    @GetMapping("/history")
    public ApiResponse<PageResult<HistoryService.HistoryItem>> history(Caller c, @RequestParam(required = false) String module,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(history.list(c, module, page, size));
    }

    @GetMapping("/history/{id}")
    public ApiResponse<HistoryService.HistoryDetail> open(Caller c, @PathVariable long id, HttpServletRequest req, HttpServletResponse res) {
        return ApiResponse.ok(history.open(c, id, req, res));
    }

    @DeleteMapping("/history/{id}")
    public ApiResponse<Void> deleteHistory(Caller c, @PathVariable long id) { history.delete(c, id); return ApiResponse.ok(); }

    // 收藏
    @GetMapping("/favorites")
    public ApiResponse<PageResult<FavoriteService.FavoriteItem>> favorites(Caller c, @RequestParam(required = false) String kind,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(favorites.list(c, kind, page, size));
    }

    @PostMapping("/favorites")
    public ApiResponse<FavoriteService.FavoriteItem> addFavorite(Caller c, @Valid @RequestBody FavoriteService.FavoriteRequest req) {
        return ApiResponse.ok(favorites.add(c, req));
    }

    @GetMapping("/favorites/{id}")
    public ApiResponse<FavoriteService.FavoriteItem> favorite(Caller c, @PathVariable long id) { return ApiResponse.ok(favorites.get(c, id)); }

    @DeleteMapping("/favorites/{id}")
    public ApiResponse<Void> deleteFavorite(Caller c, @PathVariable long id) { favorites.delete(c, id); return ApiResponse.ok(); }

    // 个人笔记
    @GetMapping("/notes")
    public ApiResponse<PageResult<NoteService.NoteItem>> notes(Caller c, @RequestParam(required = false) String targetType,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(notes.list(c, targetType, page, size));
    }

    @GetMapping("/notes/target/{targetType}/{targetId}")
    public ApiResponse<NoteService.NoteItem> noteOf(Caller c, @PathVariable String targetType, @PathVariable long targetId) {
        return ApiResponse.ok(notes.forTarget(c, targetType, targetId));
    }

    @PutMapping("/notes/target/{targetType}/{targetId}")
    public ApiResponse<NoteService.NoteItem> saveNote(Caller c, @PathVariable String targetType, @PathVariable long targetId,
                                                      @Valid @RequestBody NoteService.NoteRequest req) {
        return ApiResponse.ok(notes.save(c, targetType, targetId, req));
    }

    @GetMapping("/notes/{id}")
    public ApiResponse<NoteService.NoteItem> note(Caller c, @PathVariable long id) { return ApiResponse.ok(notes.get(c, id)); }

    @PutMapping("/notes/{id}")
    public ApiResponse<NoteService.NoteItem> updateNote(Caller c, @PathVariable long id, @Valid @RequestBody NoteService.NoteRequest req) {
        return ApiResponse.ok(notes.update(c, id, req));
    }

    @DeleteMapping("/notes/{id}")
    public ApiResponse<Void> deleteNote(Caller c, @PathVariable long id) { notes.delete(c, id); return ApiResponse.ok(); }

    // 每日签到（仅登录用户）
    @GetMapping("/checkin")
    public ApiResponse<CheckinService.Status> checkinStatus(Caller c, @RequestParam(required = false) String month) {
        return ApiResponse.ok(checkins.status(c, month));
    }

    @PostMapping("/checkin")
    public ApiResponse<CheckinService.Result> checkin(Caller c) { return ApiResponse.ok(checkins.checkin(c)); }

    // 干支历与节气（公开）
    @GetMapping("/almanac")
    public ApiResponse<AlmanacService.Almanac> almanac(@RequestParam(required = false) String date, @RequestParam(required = false) String time) {
        return ApiResponse.ok(almanac.almanac(date, time));
    }
}
