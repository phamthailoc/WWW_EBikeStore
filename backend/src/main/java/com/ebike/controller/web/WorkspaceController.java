package com.ebike.controller.web;

import com.ebike.config.order.VnPayProperties;
import com.ebike.common.constants.PermissionConstants;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WorkspaceController {

    /** When on, checkout asks the buyer to confirm their email with a code before ordering (UC-06). */
    @org.springframework.beans.factory.annotation.Value("${app.order.email-otp.required:false}")
    private boolean emailOtpRequired;

    private record Link(String label, String href) {}

    private final VnPayProperties vnPayProperties;
    private final org.springframework.context.MessageSource messages;

    public WorkspaceController(VnPayProperties vnPayProperties, org.springframework.context.MessageSource messages) {
        this.vnPayProperties = vnPayProperties;
        this.messages = messages;
    }

    /** The text for a key in the page language (Vietnamese; the shop has no English version). */
    private String m(String key, String defaultText) {
        return messages.getMessage(key, null, defaultText, org.springframework.context.i18n.LocaleContextHolder.getLocale());
    }

    @GetMapping({"/customer", "/customer/**", "/manager", "/manager/**", "/admin", "/admin/**"})
    public String workspace(HttpServletRequest request, Model model, Authentication authentication) {
        String path = request.getRequestURI();
        String role = path.startsWith("/admin") ? "admin" : path.startsWith("/manager") ? "manager" : "customer";
        // an Admin opens the staff queues under /admin/... to keep the Admin menu; the page is the same one as under /manager/...
        String canonicalPath = path.replaceFirst("^/admin/(warranty|test-rides|installments|stock-receipts)$", "/manager/$1");
        String section = canonicalPath.substring(1);
        if (section.equals("customer/warranty") && authentication != null
            && authentication.getAuthorities().stream().noneMatch(a -> PermissionConstants.Customer.PROFILE_VIEW.equals(a.getAuthority()))) {
            // staff may open /customer pages, but the warranty book API belongs to customer accounts: send them to the queue they work in
            return "redirect:/manager/warranty";
        }
        if (section.equals("customer/test-rides") && authentication != null
            && authentication.getAuthorities().stream().noneMatch(a -> "ROLE_CUSTOMER".equals(a.getAuthority()))) {
            // staff may open /customer pages, but the booking API belongs to customer accounts: send them to the schedule they work in
            return "redirect:/manager/test-rides";
        }
        String id = path.substring(path.lastIndexOf('/') + 1);
        String title;
        String api;
        String description;
        String mode = "table";
        switch (section) {
            case "customer" -> { title = m("page.customer", "Tổng quan tài khoản"); api = "/api/v1/orders"; description = m("page.customerDesc", "Đơn hàng và hoạt động gần đây của bạn."); mode = "dashboard"; }
            case "customer/orders" -> { title = m("page.orders", "Đơn hàng của tôi"); api = "/api/v1/orders"; description = m("page.ordersDesc", "Theo dõi trạng thái và thông tin giao nhận."); }
            case "customer/payments" -> { title = m("page.payments", "Lịch sử thanh toán"); api = "/api/v1/payments/history"; description = m("page.paymentsDesc", "Các giao dịch thanh toán của bạn."); }
            case "customer/notifications" -> { title = m("page.notifications", "Thông báo"); api = "/api/v1/notifications"; description = m("page.notificationsDesc", "Cập nhật về đơn hàng và tài khoản."); }
            case "customer/warranty" -> { title = m("page.warranty", "Sổ bảo hành"); api = "/api/v1/warranty/units"; description = m("page.warrantyDesc", "Xe đã nhận, hạn bảo hành và yêu cầu bảo hành của bạn."); mode = "warranty"; }
            case "customer/test-rides" -> { title = m("page.testRides", "Lịch lái thử"); api = "/api/v1/test-rides"; description = m("page.testRidesDesc", "Các lịch lái thử bạn đã đặt tại cửa hàng."); mode = "testride"; }
            case "customer/profile" -> { title = m("page.profile", "Hồ sơ cá nhân"); api = "/api/v1/auth/profile"; description = m("page.profileDesc", "Thông tin liên hệ và tùy chọn tài khoản."); mode = "profile"; }
            case "manager" -> { title = m("staff.1", "Tổng quan cửa hàng"); api = "/api/v1/manager/dashboard"; description = m("staff.2", "Đơn hàng, thanh toán và doanh thu cửa hàng."); mode = "dashboard"; }
            case "manager/orders" -> { title = m("staff.3", "Quản lý đơn hàng"); api = "/api/v1/orders"; description = m("staff.4", "Theo dõi và cập nhật các đơn xe."); }
            case "manager/payments" -> { title = m("staff.5", "Thanh toán"); api = "/api/v1/manager/payments"; description = m("staff.6", "Xác nhận giao dịch và thanh toán sau."); }
            case "manager/support" -> { title = m("staff.7", "Yêu cầu hỗ trợ"); api = "/api/v1/manager/support-requests"; description = m("staff.8", "Câu hỏi và khiếu nại khách gửi từ trang Hỗ trợ."); }
            case "manager/warranty" -> { title = m("staff.warranty", "Yêu cầu bảo hành"); api = "/api/v1/manager/warranty-claims"; description = m("staff.warrantyDesc", "Xử lý yêu cầu bảo hành khách gửi từ sổ bảo hành."); }
            case "manager/test-rides" -> { title = m("staff.testRides", "Lịch lái thử"); api = "/api/v1/manager/test-rides"; description = m("staff.testRidesDesc", "Xác nhận và theo dõi lịch lái thử khách đặt."); }
            case "manager/stock-receipts" -> { title = m("staff.stockReceipts", "Phiếu nhập kho"); api = ""; description = m("staff.stockReceiptsDesc", "Ghi nhận hàng nhập về từ nhà cung cấp; mỗi phiếu cộng tồn kho và ghi vào lịch sử."); mode = "stockreceipt"; }
            case "admin/catalog" -> { title = m("staff.catalog", "Danh mục sản phẩm"); api = ""; description = m("staff.catalogDesc", "Thêm, sửa, xóa xe và loại sản phẩm; tồn kho vẫn đi theo phiếu nhập kho và đơn hàng."); mode = "catalog"; }
            case "manager/installments" -> { title = m("staff.installments", "Hồ sơ trả góp"); api = "/api/v1/manager/installments"; description = m("staff.installmentsDesc", "Duyệt hoặc từ chối hồ sơ trả góp mô phỏng khách gửi khi đặt hàng."); mode = "installment"; }
            case "manager/customers" -> { title = m("staff.9", "Khách hàng"); api = "/api/v1/manager/customers"; description = m("staff.10", "Danh sách khách hàng và lịch sử mua."); }
            case "manager/inventory", "manager/products", "admin/inventory", "admin/products" -> { title = m("staff.11", "Kho sản phẩm"); api = "/api/v1/products"; description = m("staff.12", "Theo dõi tồn kho và tình trạng xe."); mode = "inventory"; }
            case "manager/reports" -> { title = m("staff.13", "Báo cáo doanh thu"); api = "/api/v1/manager/revenue-report"; description = m("staff.14", "Tổng hợp hoạt động kinh doanh."); mode = "dashboard"; }
            case "admin" -> { title = m("staff.15", "Bảng điều khiển quản trị"); api = "/api/v1/admin/overview"; description = m("staff.16", "Tài khoản, chương trình giá và hoạt động hệ thống."); mode = "dashboard"; }
            case "admin/pricing" -> { title = m("staff.17", "Giá và khuyến mãi"); api = "/api/v1/admin/pricing-rules"; description = m("staff.18", "Quản lý phí dịch vụ và chiến dịch ưu đãi."); mode = "pricing"; }
            case "admin/accounts" -> { title = m("staff.19", "Tài khoản và phân quyền"); api = "/api/v1/admin/accounts"; description = m("staff.20", "Quản lý tài khoản và vai trò truy cập."); mode = "accounts"; }
            case "admin/roles" -> { title = m("staff.21", "Vai trò và quyền"); api = "/api/v1/admin/roles"; description = m("staff.22", "Mỗi vai trò được làm những gì trong hệ thống."); }
            case "admin/audit-logs" -> { title = m("staff.23", "Nhật ký hoạt động"); api = "/api/v1/admin/audit-logs"; description = m("staff.24", "100 thao tác quản trị gần nhất."); }
            case "admin/users" -> { title = m("staff.25", "Người dùng"); api = "/api/v1/admin/accounts?type=CUSTOMER"; description = m("staff.26", "Danh sách tài khoản khách hàng."); }
            default -> {
                if (path.startsWith("/customer/orders/")) { title = m("page.orderDetail", "Chi tiết đơn hàng"); api = "/api/v1/orders/" + id; description = m("page.orderDetailDesc", "Chi tiết và tiến trình đơn hàng."); mode = "detail"; }
                else if (path.startsWith("/manager/orders/")) { title = m("staff.27", "Chi tiết đơn hàng"); api = "/api/v1/orders/" + id; description = m("staff.28", "Cập nhật đơn hàng và giao nhận."); mode = "detail"; }
                else { title = m("page.notFound", "Không tìm thấy trang"); api = ""; description = m("page.notFoundDesc", "Đường dẫn không tồn tại."); }
            }
        }
        boolean canManageStock = authentication != null
            && authentication.getAuthorities().stream().anyMatch(a -> PermissionConstants.ProductManagement.PRODUCT_MANAGE_STOCK.equals(a.getAuthority()));
        List<Link> baseLinks = switch (role) {
            case "admin" -> List.of(new Link(m("staff.29", "Tổng quan"), "/admin"), new Link(m("staff.30", "Sản phẩm"), "/admin/products"), new Link(m("staff.31", "Kho hàng"), "/admin/inventory"), new Link(m("staff.32", "Giá & khuyến mãi"), "/admin/pricing"), new Link(m("staff.33", "Tài khoản"), "/admin/accounts"), new Link(m("staff.34", "Vai trò"), "/admin/roles"), new Link(m("staff.35", "Nhật ký"), "/admin/audit-logs"), new Link(m("staff.25", "Người dùng"), "/admin/users"), new Link(m("staff.warrantyMenu", "Bảo hành"), "/admin/warranty"), new Link(m("staff.testRideMenu", "Lái thử"), "/admin/test-rides"), new Link(m("staff.installmentMenu", "Trả góp"), "/admin/installments"));
            case "manager" -> List.of(new Link(m("staff.29", "Tổng quan"), "/manager"), new Link(m("staff.36", "Đơn hàng"), "/manager/orders"), new Link(m("staff.5", "Thanh toán"), "/manager/payments"), new Link(m("staff.9", "Khách hàng"), "/manager/customers"), new Link(m("staff.37", "Hỗ trợ"), "/manager/support"), new Link(m("staff.warrantyMenu", "Bảo hành"), "/manager/warranty"), new Link(m("staff.testRideMenu", "Lái thử"), "/manager/test-rides"), new Link(m("staff.installmentMenu", "Trả góp"), "/manager/installments"), new Link(m("staff.31", "Kho hàng"), "/manager/inventory"), new Link(m("staff.30", "Sản phẩm"), "/manager/products"), new Link(m("staff.38", "Báo cáo"), "/manager/reports"));
            default -> List.of(new Link(m("menu.overview", "Tổng quan"), "/customer"), new Link(m("menu.orders", "Đơn hàng"), "/customer/orders"), new Link(m("menu.payments", "Thanh toán"), "/customer/payments"), new Link(m("menu.notifications", "Thông báo"), "/customer/notifications"), new Link(m("menu.warranty", "Bảo hành"), "/customer/warranty"), new Link(m("menu.testRide", "Lái thử"), "/customer/test-rides"), new Link(m("menu.profile", "Hồ sơ"), "/customer/profile"), new Link(m("menu.favourites", "Yêu thích"), "/favorites"));
        };
        // V26: the receipts menu entry only for staff who may add stock (it sits after the stock page); the page itself says so if someone opens it without the permission
        List<Link> links = new java.util.ArrayList<>(baseLinks);
        if (canManageStock && !role.equals("customer")) {
            int stockAt = -1;
            for (int i = 0; i < links.size(); i++) {
                if (links.get(i).href().endsWith("/inventory")) {
                    stockAt = i;
                }
            }
            links.add(stockAt + 1, new Link(m("staff.stockReceiptsMenu", "Nhập kho"), "/manager/stock-receipts"));
        }
        // the catalogue (add, edit, delete bikes and categories) is the admin's back-end page; it sits right after the product list
        if (role.equals("admin")) {
            int productsAt = -1;
            for (int i = 0; i < links.size(); i++) {
                if (links.get(i).href().equals("/admin/products")) {
                    productsAt = i;
                }
            }
            links.add(productsAt + 1, new Link(m("staff.catalogMenu", "Danh mục xe"), "/admin/catalog"));
        }
        model.addAttribute("canManageStock", canManageStock);
        // V28: the "Export to Excel" button of the order list and of the revenue report, only for staff the export endpoint will serve (the report needs its own permission)
        String exportPermission = section.equals("manager/orders") ? PermissionConstants.OrderManagement.ORDER_VIEW_ALL
            : section.equals("manager/reports") ? PermissionConstants.Reporting.REPORT_VIEW : null;
        boolean canExport = exportPermission != null && authentication != null
            && authentication.getAuthorities().stream().anyMatch(a -> exportPermission.equals(a.getAuthority()));
        model.addAttribute("canExport", canExport);
        model.addAttribute("workspaceRole", role);
        model.addAttribute("title", title);
        model.addAttribute("description", description);
        model.addAttribute("api", api);
        model.addAttribute("secondaryApi", section.equals("admin/pricing") ? "/api/v1/admin/promotions" : "");
        model.addAttribute("mode", mode);
        // V27: the PDF download buttons are on the order page and on the Manager warranty queue
        model.addAttribute("loadDocuments", "detail".equals(mode) || "warranty".equals(mode) || "manager/warranty".equals(section) || canExport);
        model.addAttribute("links", links);
        model.addAttribute("activePath", path);
        model.addAttribute("pageKey", canonicalPath);
        model.addAttribute("vnpayEnabled", vnPayProperties.isConfigured());
        // staff with the view permission only must not be offered buttons the server will refuse (confirming a test ride needs the update permission)
        model.addAttribute("canUpdateOrders", authentication != null
            && authentication.getAuthorities().stream().anyMatch(a -> PermissionConstants.OrderManagement.ORDER_UPDATE_STATUS.equals(a.getAuthority())));
        return "store/workspace";
    }

    @GetMapping("/chatbot")
    public String chatbotPopup() {
        return "redirect:/?chat=1";
    }

    @GetMapping("/compare")
    public String retiredComparisonPage() {
        return "redirect:/products";
    }

    @GetMapping({"/cart", "/favorites", "/checkout", "/checkout/success", "/payment/return", "/support", "/warranty"})
    public String customerFlow(HttpServletRequest request, Model model) {
        String path = request.getRequestURI();
        String title = switch (path) {
            case "/cart" -> m("flow.cart", "Giỏ hàng của bạn");
            case "/favorites" -> m("flow.favourites", "Sản phẩm yêu thích");
            case "/checkout" -> m("flow.checkout", "Thanh toán đơn hàng");
            case "/checkout/success" -> m("flow.success", "Đặt hàng thành công");
            case "/payment/return" -> m("flow.paymentResult", "Kết quả thanh toán");
            case "/support" -> m("flow.support", "Hỗ trợ khách hàng");
            case "/warranty" -> m("flow.warranty", "Tra cứu bảo hành");
            default -> m("flow.assistant", "Trợ lý KINETIC");
        };
        String api = switch (path) {
            case "/favorites" -> "/api/v1/favorites";
            case "/support" -> "/api/v1/showrooms";
            default -> "";
        };
        model.addAttribute("title", title);
        model.addAttribute("api", api);
        model.addAttribute("flow", path.substring(1).replace('/', '-'));
        model.addAttribute("vnpayEnabled", vnPayProperties.isConfigured());
        model.addAttribute("emailOtpRequired", emailOtpRequired);
        return "store/flow";
    }
}

