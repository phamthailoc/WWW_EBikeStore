package com.ebike.controller.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

/**
 * The HTML pages (not the REST API, which answers in JSON through ApiExceptionHandler): an unknown product or a bad query value
 * shows a page with the normal header and a way back, instead of the JSON body.
 */
@ControllerAdvice(assignableTypes = {StorefrontController.class, WorkspaceController.class})
public class WebExceptionHandler {
    private final ThemeModelAdvice theme;

    public WebExceptionHandler(ThemeModelAdvice theme) {
        this.theme = theme;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ModelAndView handleResponseStatus(ResponseStatusException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == null) status = HttpStatus.INTERNAL_SERVER_ERROR;
        String reason = exception.getReason();
        return page(status, reason == null || reason.isBlank() ? null : reason);
    }

    /** A query or path value of the wrong type, such as /products?page=abc. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ModelAndView handleBadArgument(MethodArgumentTypeMismatchException exception) {
        return page(HttpStatus.BAD_REQUEST, "Giá trị của tham số \"" + exception.getName() + "\" không hợp lệ.");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ModelAndView handleMissingParameter(MissingServletRequestParameterException exception) {
        return page(HttpStatus.BAD_REQUEST, "Thiếu tham số \"" + exception.getParameterName() + "\".");
    }

    private ModelAndView page(HttpStatus status, String message) {
        boolean notFound = status == HttpStatus.NOT_FOUND;
        ModelAndView view = new ModelAndView("store/error");
        view.setStatus(status);
        // the model attributes of ThemeModelAdvice are not added to an exception page: add them here (the saved theme, the account link)
        view.addObject("userTheme", theme.userTheme());
        view.addObject("accountHome", theme.accountHome());
        view.addObject("errorStatus", status.value());
        view.addObject("errorTitle", notFound ? "Không tìm thấy trang" : status.is4xxClientError() ? "Yêu cầu không hợp lệ" : "Có lỗi xảy ra");
        view.addObject("errorMessage", message != null ? message
            : notFound ? "Trang hoặc sản phẩm bạn tìm không tồn tại hoặc đã bị gỡ." : "Không thể hiển thị trang này.");
        return view;
    }
}
