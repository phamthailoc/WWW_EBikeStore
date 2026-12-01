(() => {
  const body = document.body, page = body.dataset.page || '', api = body.dataset.api || '', secondaryApi = body.dataset.secondaryApi || '', mode = body.dataset.mode || 'table';
  const notice = document.querySelector('#notice'), loading = document.querySelector('#loading'), empty = document.querySelector('#empty'), table = document.querySelector('#data-table'), metrics = document.querySelector('#metrics'), profile = document.querySelector('#profile');
  let promotions = [], records = [], lastHasNext = null;
  const names = {colorName:'Màu',frameNumber:'Số khung',warrantyEndsAt:'Bảo hành đến',coverage:'Bảo hành',nextMaintenanceAt:'Bảo dưỡng tiếp theo',claimStatus:'Yêu cầu bảo hành',outOfWarranty:'Ngoài bảo hành',totalSpent:'Tổng chi tiêu',subject:'Tiêu đề',staffNote:'Ghi chú xử lý',stockStatus:'Tình trạng kho',permissions:'Quyền',id:'Mã',name:'Tên',slug:'Đường dẫn',description:'Mô tả',price:'Giá',discountPrice:'Giá ưu đãi',rating:'Đánh giá',reviewCount:'Lượt đánh giá',stockQuantity:'Tồn kho',featured:'Nổi bật',category:'Danh mục',images:'Hình ảnh',orderId:'Mã đơn hàng',orderNumber:'Mã đơn hàng',status:'Trạng thái',createdAt:'Ngày tạo',updatedAt:'Cập nhật',totalAmount:'Tổng tiền',paymentMethod:'Phương thức thanh toán',paymentStatus:'Trạng thái thanh toán',customerName:'Khách hàng',customerEmail:'Email khách hàng',email:'Email',phone:'Điện thoại',phoneNumber:'Điện thoại',role:'Vai trò',roles:'Vai trò',username:'Tài khoản',accountType:'Loại tài khoản',amount:'Số tiền',code:'Mã ưu đãi',campaignName:'Chiến dịch',discountType:'Loại ưu đãi',discountValue:'Giá trị ưu đãi',startsAt:'Bắt đầu',endsAt:'Kết thúc',totalOrders:'Tổng đơn hàng',successfulOrders:'Đơn hoàn tất',pendingOrders:'Đơn đang chờ',unpaidPayLaterOrders:'Đơn trả sau chưa thu',unpaidInstallmentDownPayments:'Khoản trả trước trả góp chưa thu',todayRevenue:'Doanh thu hôm nay',weekRevenue:'Doanh thu tuần',monthRevenue:'Doanh thu tháng',totalRevenue:'Tổng doanh thu',totalAccounts:'Tổng tài khoản',adminAccounts:'Tài khoản quản trị',customerAccounts:'Tài khoản khách hàng',lockedAccounts:'Tài khoản bị khóa',verified:'Đã xác minh',readAt:'Ngày đã đọc',action:'Thao tác',actor:'Người thực hiện',target:'Mục tiêu',ipAddress:'Địa chỉ IP',type:'Loại',message:'Nội dung',title:'Tiêu đề',quantitySold:'Đã bán',productName:'Sản phẩm',unit:'Đơn vị',effectiveFrom:'Có hiệu lực từ',transactionReference:'Mã giao dịch',paidAt:'Ngày thanh toán',subtotal:'Tạm tính',shippingFee:'Phí giao xe',discountAmount:'Giảm giá',registrationFee:'Phí đăng ký',includeRegistrationService:'Dịch vụ hồ sơ',notes:'Ghi chú',shipment:'Giao nhận',label:'Kỳ báo cáo',orderCount:'Số đơn hàng',revenue:'Doanh thu'};
  // the audit log and the roles list name some columns differently from the other tables
  const auditNames = {createdAt:'Thời gian',action:'Hành động',target:'Đối tượng'};
  const roleNames = {role:'Mã vai trò',title:'Vai trò'};
  const warrantyNames = {productName:'Xe',description:'Mô tả sự cố'};
  const rideNames = {productName:'Xe',showroomName:'Cửa hàng',showroomAddress:'Địa chỉ',slotStart:'Khung giờ',contactPhone:'Điện thoại',customerNote:'Ghi chú của khách'};
  // V24: the instalment queue's column names
  const installNames = {vehicles:'Xe',orderTotal:'Giá trị đơn',downPayment:'Trả trước',termMonths:'Kỳ hạn',monthlyPayment:'Trả mỗi tháng',monthlyIncome:'Thu nhập khai',idNumberMasked:'Số CCCD (che)',reviewBefore:'Hạn duyệt'};
  const label = key => (page === '/admin/accounts' && ({name:'Tài khoản',status:'Trạng thái và xác minh'})[key]) || (page === '/manager/orders' && ({orderNumber:'Đơn hàng',customerEmail:'Khách hàng',paymentMethod:'Thanh toán'})[key]) || ((page === '/admin/audit-logs' || page === '/admin') && auditNames[key]) || (page === '/admin/roles' && roleNames[key]) || (/installments$/.test(page) && installNames[key]) || (/warranty$/.test(page) && warrantyNames[key]) || (/test-rides$/.test(page) && rideNames[key]) || names[key] || key.replace(/([A-Z])/g, ' $1').replace(/^./, c => c.toUpperCase());
  const escape = value => String(value).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const orderStatusText={PENDING:'Chờ xử lý',CONFIRMED:'Đã xác nhận',PROCESSING:'Đang xử lý',READY_FOR_PICKUP:'Chờ lấy',SHIPPED:'Đang giao',DELIVERED:'Đã giao',CANCELLED:'Đã hủy'};
  const warrantyStatusText={NEW:'Mới gửi',RECEIVED:'Đã tiếp nhận',REPAIRING:'Đang sửa',DONE:'Đã hoàn tất',REJECTED:'Bị từ chối'};
  const warrantyStepText={RECEIVED:'Tiếp nhận',REPAIRING:'Bắt đầu sửa',DONE:'Hoàn tất',REJECTED:'Từ chối'};
  const rideStatusText={REQUESTED:'Chờ xác nhận',CONFIRMED:'Đã xác nhận',DONE:'Đã lái thử',CANCELLED:'Đã hủy',NO_SHOW:'Không đến'};
  const rideStepText={CONFIRMED:'Xác nhận',DONE:'Đã lái thử',NO_SHOW:'Khách không đến',CANCELLED:'Hủy lịch'};
  const isRidePage=/test-rides$/.test(page);
  const isInstallPage=/installments$/.test(page);
  const installStatusText={PENDING:'Chờ duyệt',APPROVED:'Đã duyệt',REJECTED:'Bị từ chối',CANCELLED:'Đã hủy'};
  const installMoneyKeys=['orderTotal','downPayment','financed','monthlyPayment','totalPayable','monthlyIncome'];
  const canUpdate=body.dataset.canUpdate==='true'; // the account may change statuses (view-only staff see the schedule without the buttons)
  // who cancelled a test ride (cancelledBy comes from the API); the staff read it as "customer cancelled", the customer as "you cancelled"
  const rideCancelText=row=>{const staff=page==='/manager/test-rides';return {CUSTOMER:staff?(row.cancelledByCustomerAt?'Khách hủy sau khi đã xác nhận':'Khách hủy'):'Bạn đã hủy',STORE:'Cửa hàng hủy',EXPIRED:'Hết hạn, cửa hàng chưa xác nhận',ERASED:'Khách đã xóa tài khoản'}[row.cancelledBy]||null};
  const warrantyNext={NEW:['RECEIVED','REJECTED'],RECEIVED:['REPAIRING','DONE','REJECTED'],REPAIRING:['DONE','REJECTED']};
  const valueText = {
    claimStatus:warrantyStatusText,
    coverage:{ACTIVE:'Còn bảo hành',EXPIRED:'Hết bảo hành',UNKNOWN:'Chưa có thời hạn bảo hành',NOT_STARTED:'Chưa bàn giao'},
    orderStatus:orderStatusText,
    paymentStatus:{PENDING:'Chờ thanh toán',AUTHORIZED:'Đã ủy quyền',PAID:'Đã thanh toán',FAILED:'Thất bại',CANCELLED:'Đã hủy',REFUNDED:'Đã hoàn tiền'},
    type:{WARRANTY_CLAIM:'Yêu cầu bảo hành',MAINTENANCE_DUE:'Đến hạn bảo dưỡng',ORDER_CREATED:'Đơn hàng mới',ORDER_STATUS_CHANGED:'Cập nhật đơn hàng',ORDER_STATUS:'Cập nhật đơn hàng',PAYMENT_STATUS_CHANGED:'Cập nhật thanh toán',PAYMENT_SUCCESS:'Thanh toán thành công',PAYMENT_FAILED:'Thanh toán thất bại',STOCK_ALERT:'Xe có hàng lại',TEST_RIDE:'Lịch lái thử',INSTALLMENT:'Hồ sơ trả góp'},
    paymentMethod:{PAY_LATER:'Thanh toán khi nhận xe',VNPAY:'VNPay',INSTALLMENT:'Trả góp (mô phỏng)'},
    // NEW is the support page's "Mới", but on the warranty queue it is "Mới gửi" like everywhere else in the warranty book
    status:{...orderStatusText,...warrantyStatusText,NEW:/warranty$/.test(page)?warrantyStatusText.NEW:'Mới',IN_PROGRESS:'Đang xử lý',RESOLVED:'Đã giải quyết'}
  };
  const emptyText = {'/manager/installments':'Không có hồ sơ trả góp nào đang chờ duyệt.','/customer/test-rides':'Bạn chưa đặt lịch lái thử nào. Mở trang một chiếc xe và bấm "Đặt lịch lái thử".','/manager/test-rides':'Không có lịch lái thử nào đang chờ xử lý.','/customer/warranty':'Chưa có xe nào được giao. Xe của bạn sẽ hiện ở đây sau khi đơn hàng được giao.','/manager/warranty':'Chưa có yêu cầu bảo hành nào.'};
  const localeTag = () => 'vi-VN';
  const isoDateKeys = ['warrantyEndsAt','nextMaintenanceAt','createdAt','updatedAt'];
  // Warranty pages show dates in the page language (the ISO value stays in data-iso); other pages keep what the API sent.
  const warrantyDate = (value,key) => {
    if (typeof value === 'string' && isInstallPage && (key === 'createdAt' || key === 'reviewedAt' || key === 'reviewBefore')) { const when = new Date(value); return isNaN(when) ? null : window.KineticInstallment ? window.KineticInstallment.when(value) : when.toLocaleString(localeTag()); }
    if (typeof value === 'string' && isRidePage && (key === 'slotStart' || key === 'createdAt')) { const when = new Date(value); return isNaN(when) ? null : when.toLocaleString(localeTag(), key === 'slotStart' ? {weekday:'short',day:'2-digit',month:'2-digit',year:'numeric',hour:'2-digit',minute:'2-digit'} : undefined); }
    if (typeof value !== 'string' || !/warranty$/.test(page) || !isoDateKeys.includes(key)) return null;
    if (key === 'createdAt' || key === 'updatedAt') { const when = new Date(value); return isNaN(when) ? null : when.toLocaleString(localeTag()); }
    const [y,m,d] = value.slice(0,10).split('-').map(Number);
    return new Date(y,m-1,d).toLocaleDateString(localeTag());
  };
  const human = (value,key='') => {
    if (key === 'description' && value === '' && page === '/manager/warranty') return '(đã xóa)';
    const when = warrantyDate(value,key);
    if (when) return when;
    if (value == null) return '-';
    // any other date-time the API sends (account created, audit log, price in effect, support request) reads as a date and a time, not as ISO text
    if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(value)) { const stamp = new Date(value); if (!isNaN(stamp)) return stamp.toLocaleString(localeTag()); }
    const dictionary = isRidePage && key === 'status' ? rideStatusText : isInstallPage && key === 'status' ? installStatusText : valueText[key];
    if (dictionary && dictionary[value]) return dictionary[value];
    if (isInstallPage && typeof value === 'number' && installMoneyKeys.includes(key)) return window.KineticCart.money(value);
    if (isInstallPage && key === 'termMonths') return value + ' ' + 'tháng';
    if (typeof value === 'object') return Array.isArray(value) ? value.map(item=>typeof item==='object'?(item.name||item.colorName||''):String(item)).join(', ') : (value.name || value.colorName || value.label || '');
    if (typeof value === 'boolean') return value ? 'Có' : 'Không';
    if (typeof value === 'number' && /amount|price|revenue|spent|fee/i.test(key)) return window.KineticCart.money(value);
    return String(value);
  };
  const tell = (message,error=false) => { notice.textContent=message; notice.hidden=false; notice.classList.toggle('error',error); };
  // Server errors come back as JSON ({status, error, message}); show only the message, not the raw body.
  const errorText = async(r,fallback) => { const body=await r.text(); try{const j=JSON.parse(body); if(j&&typeof j.message==='string'&&j.message.trim())return j.message.trim()}catch(ignored){} return body.slice(0,240)||fallback; };
  const get = async url => { const r=await fetch(url,{credentials:'same-origin',headers:{Accept:'application/json'}}); if(r.status===401){location.href='/login?returnTo='+encodeURIComponent(location.pathname);throw Error('Vui lòng đăng nhập để tiếp tục.')} if(!r.ok)throw Error(await errorText(r,'Không tải được dữ liệu.')); lastHasNext=r.headers.get('X-Has-Next'); return r.status===204?null:r.json(); };
  const send = async(url,method,data) => { const r=await fetch(url,{method,credentials:'same-origin',headers:{'Content-Type':'application/json',Accept:'application/json'},body:data===undefined?undefined:JSON.stringify(data)});if(r.status===401){location.href='/login';throw Error('Phiên đăng nhập đã hết hạn.')}if(!r.ok){const e=Error(await errorText(r,'Không thể lưu thay đổi.'));e.status=r.status;throw e}return r.status===204?null:r.json(); };
  const vnpayEnabled = body.dataset.vnpayEnabled === 'true';
  // VNPay orders have no payment row until the first payment URL is created, so a missing method also means VNPay.
  // the reasons the server writes itself are Vietnamese text: show them in the page language (a rejected application keeps the staff's own words after the prefix)
  const cancelReasonText=reason=>{const prefix='Hồ sơ trả góp bị từ chối: ';return reason.startsWith(prefix)?(prefix)+reason.slice(prefix.length):(reason)};
  const awaitsVnPay = row => vnpayEnabled && row.orderNumber != null && row.status !== 'CANCELLED'
    && (row.paymentMethod == null || row.paymentMethod === 'VNPAY') && !['PAID','REFUNDED'].includes(row.paymentStatus);
  let bulkReviews={};
  const bulkReviewHtml=id=>{
    const review=bulkReviews[id];
    if(!review)return '';
    return `<small class="bulk-review-flag ${review.verified?'is-verified':''}">${review.vehiclesIn24Hours} xe/24 giờ · ${review.verified?'Đã xác minh':'Cần xác minh'}</small>`;
  };
  const actionFor = row => {
    const id=row.id??row.orderId??row.paymentId??row.productId, buttons=[];
    if(page==='/manager/payments'&&id!=null&&(row.paymentMethod==='PAY_LATER'||(row.paymentMethod==='INSTALLMENT'&&row.installmentStatus==='APPROVED'&&!row.downPaymentOverdue))&&(row.paymentStatus==='PENDING'||(row.paymentMethod==='INSTALLMENT'&&row.paymentStatus==='FAILED'))&&row.orderStatus!=='CANCELLED')buttons.push(`<button class="table-action" data-action="confirm-payment" data-id="${id}">${'Xác nhận đã thu'}</button>`);
    if(page==='/manager/payments'&&id!=null&&row.paymentStatus==='PAID'&&row.orderStatus==='CANCELLED')buttons.push(`<button class="table-action" data-action="refund-payment" data-id="${id}">${'Ghi nhận hoàn tiền'}</button>`);
    if(page.startsWith('/manager/orders')&&id!=null&&canUpdate&&bulkReviews[id]?.requiresVerification)buttons.push(`<button class="table-action" data-action="verify-bulk" data-id="${id}" aria-label="Đánh dấu đã xác minh">Đã xác minh</button>`);
    if(page==='/manager/orders'&&id!=null&&orderSteps(row).length)buttons.push(`<select class="table-action" data-action="order-status" data-id="${id}" aria-label="Đổi trạng thái đơn ${escape(row.orderNumber||id)}"><option value="">Đổi trạng thái…</option>${orderSteps(row).map(s=>`<option value="${s}">${stepText(s,row)}</option>`).join('')}</select>`);
    if(page.startsWith('/manager')&&id!=null&&(page.includes('inventory')||page.includes('products')))buttons.push(`<button class="table-action" data-action="stock" data-id="${id}" data-slug="${escape(row.slug||'')}" data-stock="${row.stockQuantity??0}">${'Cập nhật tồn kho'}</button><button class="table-action" data-action="images" data-id="${id}" data-slug="${escape(row.slug||'')}" data-name="${escape(row.name||'')}">${'Quản lý ảnh'}</button><button class="table-action" data-action="stock-history" data-id="${id}" data-name="${escape(row.name||'')}">${'Lịch sử tồn kho'}</button>`);
    if(page.startsWith('/admin')&&id!=null&&(page.includes('inventory')||page.includes('products')))buttons.push(`<button class="table-action" data-action="stock" data-id="${id}" data-slug="${escape(row.slug||'')}" data-stock="${row.stockQuantity??0}">${'Cập nhật tồn kho'}</button><button class="table-action" data-action="images" data-id="${id}" data-slug="${escape(row.slug||'')}" data-name="${escape(row.name||'')}">${'Quản lý ảnh'}</button><button class="table-action" data-action="stock-history" data-id="${id}" data-name="${escape(row.name||'')}">${'Lịch sử tồn kho'}</button>`);
    if(page==='/admin/accounts'&&id!=null)buttons.push(`<button class="table-action" data-action="account-detail" data-id="${id}">${'Chi tiết'}</button><button class="table-action" data-action="role" data-id="${id}">${'Đổi vai trò'}</button><button class="table-action" data-action="account-status" data-id="${id}" data-status="${row.status||'ACTIVE'}">${row.status==='ACTIVE'?'Vô hiệu hóa':'Kích hoạt lại'}</button><button class="table-action" data-action="delete-account" data-id="${id}" data-email="${escape(row.email||'')}">${'Xóa'}</button>`);
    if(page==='/admin/pricing'&&id!=null)buttons.push(`<button class="table-action" data-action="pricing" data-id="${id}" data-code="${escape(row.code||'')}" data-amount="${row.amount||0}" data-status="${row.status||''}">${'Sửa quy tắc'}</button>${/^INSTALLMENT_RATE_/.test(row.code||'')?`<button class="table-action" data-action="pricing-status" data-id="${id}" data-amount="${row.amount||0}" data-status="${row.status||''}">${row.status==='INACTIVE'?'Bật kỳ hạn':'Ngừng kỳ hạn'}</button>`:''}`);
    if(page==='/manager/support'&&id!=null){if(row.status==='NEW')buttons.push(`<button class="table-action" data-action="support-status" data-id="${id}" data-status="IN_PROGRESS">${'Nhận xử lý'}</button>`);if(row.status!=='RESOLVED')buttons.push(`<button class="table-action" data-action="support-status" data-id="${id}" data-status="RESOLVED">${'Đã giải quyết'}</button>`);else buttons.push(`<button class="table-action" data-action="support-status" data-id="${id}" data-status="IN_PROGRESS">${'Mở lại'}</button>`)}
    if(page==='/customer/warranty'&&id!=null&&row.orderId!=null)buttons.push(`<button type="button" class="table-action" data-doc-url="/api/v1/orders/${row.orderId}/warranty-card?unitId=${id}" data-doc-name="warranty-card.pdf">${'Tải phiếu bảo hành'}</button>`);
    if(page==='/customer/warranty'&&id!=null&&!('NEW,RECEIVED,REPAIRING').split(',').includes(row.claimStatus))buttons.push(`<button class="table-action" data-action="warranty-claim" data-id="${id}" data-name="${escape(row.productName||'')}" data-frame="${escape(row.frameNumber||'')}" data-coverage="${escape(row.coverage||'')}">${'Yêu cầu bảo hành'}</button>`);
    if(page==='/manager/warranty'&&row.orderId!=null&&row.unitId!=null)buttons.push(`<button type="button" class="table-action" data-doc-url="/api/v1/orders/${row.orderId}/warranty-card?unitId=${row.unitId}" data-doc-name="warranty-card.pdf">${'Tải phiếu bảo hành'}</button>`);
    if(page==='/manager/warranty'&&id!=null&&canUpdate)(warrantyNext[row.status]||[]).forEach(s=>buttons.push(`<button class="table-action" data-action="warranty-status" data-id="${id}" data-status="${s}" data-note="${escape(row.staffNote||'')}">${warrantyStepText[s]}</button>`));
    if(page==='/manager/warranty'&&id!=null&&canUpdate&&warrantyNext[row.status])buttons.push(`<button class="table-action" data-action="warranty-status" data-id="${id}" data-status="" data-note="${escape(row.staffNote||'')}">${'Sửa ghi chú'}</button>`);
    if(page==='/customer/test-rides'&&id!=null){if(row.productSlug)buttons.push(`<a class="table-action" href="/product/${encodeURIComponent(row.productSlug)}">${'Xem xe'}</a>`);if(row.canCancel)buttons.push(`<button class="table-action" data-action="ride-cancel" data-id="${id}" data-summary="${escape((row.productName||'')+' · '+(row.showroomName||''))}">${'Hủy lịch'}</button>`)}
    if(page==='/manager/test-rides'&&id!=null&&canUpdate){(row.nextSteps||[]).forEach(s=>buttons.push(`<button class="table-action" data-action="ride-step" data-id="${id}" data-status="${s}" data-note="${escape(row.staffNote||'')}">${rideStepText[s]||s}</button>`));if(row.status==='REQUESTED'||row.status==='CONFIRMED')buttons.push(`<button class="table-action" data-action="ride-step" data-id="${id}" data-status="" data-note="${escape(row.staffNote||'')}">${'Sửa ghi chú'}</button>`)}
    if(page==='/manager/installments'&&row.orderId!=null){if(canUpdate&&row.canDecide){const summary=escape((row.orderNumber||'')+' · '+(row.customerName||''));buttons.push(`<button class="table-action" data-action="installment-decide" data-decision="APPROVE" data-id="${row.id}" data-summary="${summary}">${'Duyệt'}</button><button class="table-action" data-action="installment-decide" data-decision="REJECT" data-id="${row.id}" data-summary="${summary}">${'Từ chối'}</button>`)}buttons.push(`<a class="table-action" href="/manager/orders/${row.orderId}">${'Chi tiết đơn'}</a>`)}
    if(page==='/customer/notifications'&&safeReturnTo(row.targetUrl))buttons.push(`<a class="table-action" href="${escape(safeReturnTo(row.targetUrl))}">${'Xem chi tiết'}</a>`);
    if(page==='/customer/notifications'&&id!=null&&!row.readAt)buttons.push(`<button class="table-action" data-action="read" data-id="${id}">${'Đánh dấu đã đọc'}</button>`);
    if(page==='/customer/orders'&&id!=null&&instalmentOf[id])buttons.push(`<small class="muted">${instalmentOf[id].status==='APPROVED'?(instalmentOf[id].canPay?'Trả góp: cần trả khoản trả trước':'Trả góp: quá hạn trả trước, đơn sắp bị hủy'):(instalmentOf[id].reviewBefore&&new Date(instalmentOf[id].reviewBefore)<new Date()?'Trả góp: quá hạn duyệt, đơn sắp bị hủy':'Trả góp: chờ cửa hàng duyệt')}</small>`);
    if(page.startsWith('/customer/orders')&&id!=null&&awaitsVnPay(row))buttons.push(`<button class="table-action" data-action="pay-vnpay" data-id="${id}">${'Thanh toán VNPay'}</button>`);
    if(page.startsWith('/customer/orders')&&id!=null&&['PENDING','CONFIRMED','PROCESSING'].includes(row.status))buttons.push(`<button class="table-action" data-action="cancel-order" data-id="${id}">${'Hủy đơn'}</button>`);
    if(page==='/favorites'&&id!=null)buttons.push(`<a class="table-action" href="/product/${encodeURIComponent(row.slug||'')}">${'Xem xe'}</a><button class="table-action" data-action="remove-favorite" data-id="${id}">${'Bỏ yêu thích'}</button>`);
    if((page==='/customer/orders'||page==='/manager/orders'||page==='/manager')&&id!=null)buttons.push(`<a class="table-action" href="${page.startsWith('/manager')?'/manager':'/customer'}/orders/${id}">${'Chi tiết'}</a>`);
    return buttons.length?`<div class="product-action">${buttons.join('')}</div>`:'';
  };
  const orderSummaryColumns=['orderNumber','status','totalAmount','paymentMethod','paymentStatus','createdAt','updatedAt'];
  const columnsForPage = {
    '/admin/accounts':['name','email','role','status','createdAt'],
    '/admin/roles':['role','title','description','permissions'],
    '/admin/audit-logs':['createdAt','actor','action','target','ipAddress'],
    '/admin/users':['id','name','username','email','role','status','verified','createdAt'],
    '/admin/pricing':['id','code','name','amount','unit','status','effectiveFrom'],
    '/manager':['id','orderNumber','status','totalAmount','paymentMethod','paymentStatus','createdAt'],
    '/manager/reports':['label','orderCount','revenue'],
    '/manager/orders':['orderNumber','customerEmail','status','totalAmount','paymentMethod'],
    '/manager/payments':['orderNumber','customerName','amount','paymentStatus','transactionReference'],
    '/manager/support':['id','customerName','email','phone','subject','message','status','staffNote','createdAt'],
    '/manager/customers':['id','customerName','username','email','orderCount','totalSpent','createdAt'],
    '/manager/inventory':['id','name','price','stockQuantity','stockStatus','featured'],
    '/manager/products':['id','name','price','stockQuantity','stockStatus','featured'],
    '/admin/inventory':['id','name','price','stockQuantity','stockStatus','featured'],
    '/admin/products':['id','name','price','stockQuantity','stockStatus','featured'],
    '/customer/orders':['id','orderNumber','status','totalAmount','paymentMethod','paymentStatus','createdAt'],
    '/customer/payments':['id','orderNumber','amount','paymentMethod','paymentStatus','createdAt'],
    '/customer/warranty':['productName','colorName','frameNumber','warrantyEndsAt','coverage','nextMaintenanceAt','claimStatus'],
    '/manager/warranty':['id','customerName','phone','orderNumber','productName','frameNumber','description','status','outOfWarranty','staffNote','createdAt'],
    '/customer/test-rides':['productName','showroomName','showroomAddress','slotStart','status','staffNote'],
    '/manager/installments':['orderNumber','customerName','vehicles','orderTotal','downPayment','termMonths','monthlyPayment','monthlyIncome','idNumberMasked','status','createdAt','reviewBefore'],
    '/manager/test-rides':['id','customerName','contactPhone','productName','showroomName','slotStart','status','customerNote','staffNote'],
    '/customer/notifications':['id','title','message','type','createdAt','readAt']
  };
  // A long fault description or note would make the queue row very tall: show the first lines and keep the whole text in the tooltip.
  const CLAMPED_KEYS = {'/manager/warranty':['description','staffNote'],'/manager/test-rides':['customerNote','staffNote'],'/customer/test-rides':['staffNote']};
  // the payment row of an instalment order is its down payment: "paid" there must not read as the whole order being paid
  const downPaymentPaid = (method,status) => method === 'INSTALLMENT' && status === 'PAID' ? 'Đã trả trước' : null;
  // Admin pricing rules: what the box asks for (unit and ceiling, as the server checks them), a Vietnamese decimal comma for litres (1,8), and the
  // amount column shown in the rule's own unit (litres per 100 km are not dong)
  const pricingPrompt = code => /^INSTALLMENT_RATE_/.test(code) ? 'Lãi suất trả góp (%/năm, từ 0 đến 60)'
    : code === 'SAVINGS_ELECTRICITY_PRICE' ? 'Giá một kWh điện (VND, lớn hơn 0 và không quá 20.000)'
    : code === 'SAVINGS_PETROL_PRICE' ? 'Giá một lít xăng (VND, lớn hơn 0 và không quá 200.000)'
    : /^SAVINGS_PETROL_USE_/.test(code) ? 'Lít xăng cho 100 km (lớn hơn 0 và không quá 10, có thể nhập 1,8)' : 'Số tiền áp dụng';
  const pricingAmount = (code,text) => {
    const typed = text.trim();
    // a price in dong may be typed with thousands dots (2.900): read it as 2900, not 2.9; litres per 100 km keep their decimal comma
    const grouped = /^\d{1,3}(\.\d{3})+$/.test(typed) && !/^SAVINGS_PETROL_USE_/.test(code) ? typed.replace(/\./g,'') : typed;
    const amount = Number(/^SAVINGS_PETROL_USE_/.test(code) && /^\d+,\d+$/.test(typed) ? typed.replace(',','.') : grouped);
    return Number.isFinite(amount) && amount >= 0 ? amount : null;
  };
  const pricingCell = (row,k) => {
    if (page !== '/admin/pricing') return null;
    if ((k === 'name' || k === 'unit') && typeof row[k] === 'string') return (row[k]);
    if (k === 'amount' && typeof row.amount === 'number' && row.unit && !/^VND/.test(row.unit)) return new Intl.NumberFormat(localeTag(),{maximumFractionDigits:2}).format(row.amount) + ' ' + (row.unit);
    return null;
  };
  // M-21: money taken for an order that was cancelled (a late VNPay result): the manager sees it needs a refund, the customer that the shop will get in touch
  const refundText = (paymentStatus,orderStatus) => paymentStatus === 'PAID' && orderStatus === 'CANCELLED' ? (page.startsWith('/customer') ? 'Đã thanh toán — cửa hàng sẽ liên hệ hoàn tiền' : 'Đã thanh toán, cần hoàn tiền') : null;
  const rowRefundText = row => refundText(row.paymentStatus, row.orderStatus || row.status);
  const cellHtml = (row,k) => {
    if (page === '/admin/accounts') {
      if (k === 'name') return `<div class="order-cell"><strong>${escape(row.name||row.username||'-')}</strong><span>${escape(row.username||'-')}</span><small>Mã tài khoản: ${escape(row.id)}</small></div>`;
      if (k === 'role') return escape(({ADMIN:'Quản trị viên',MANAGER:'Quản lý',CUSTOMER:'Khách hàng'})[row.role]||row.role||'-');
      if (k === 'status') return `<div class="order-cell"><span class="order-state">${escape(({ACTIVE:'Đang hoạt động',INACTIVE:'Đã vô hiệu hóa'})[row.status]||row.status||'-')}</span><small>Email: ${row.verified?'Đã xác minh':'Chưa xác minh'}</small></div>`;
    }
    if (page === '/manager/payments') {
      if (k === 'orderNumber') return `<div class="order-cell"><a href="/manager/orders/${Number(row.orderId)}">${escape(row.orderNumber)}</a><small>Mã thanh toán: ${escape(row.id)}</small></div>`;
      if (k === 'amount') return `<div class="order-cell"><strong>${escape(human(row.amount,'amount'))}</strong><span>${escape(human(row.paymentMethod,'paymentMethod'))}</span></div>`;
      if (k === 'paymentStatus') return `<div class="order-cell"><span class="order-state order-state-${escape(String(row.paymentStatus||'').toLowerCase())}">${escape(rowRefundText(row)||downPaymentPaid(row.paymentMethod,row.paymentStatus)||human(row.paymentStatus,'paymentStatus'))}</span><small>${row.paidAt?`Ngày thanh toán: ${escape(when(row.paidAt))}`:'Chưa có ngày thanh toán'}</small></div>`;
    }
    if (page === '/manager/orders') {
      if (k === 'orderNumber') return `<div class="order-cell"><a href="/manager/orders/${Number(row.id)}">${escape(row.orderNumber)}</a><small>${escape(when(row.createdAt))}</small>${bulkReviewHtml(row.id)}</div>`;
      if (k === 'paymentMethod') return `<div class="order-cell"><span>${escape(human(row.paymentMethod,'paymentMethod'))}</span><span class="order-state order-state-${escape(String(row.paymentStatus||'').toLowerCase())}">${escape(rowRefundText(row)||downPaymentPaid(row.paymentMethod,row.paymentStatus)||human(row.paymentStatus,'paymentStatus'))}</span></div>`;
      if (k === 'status') return `<span class="order-state order-state-${escape(String(row.status||'').toLowerCase())}">${escape(human(row.status,'status'))}</span>`;
    }
    if (k === 'paymentStatus' && rowRefundText(row)) return escape(rowRefundText(row));
    const text = pricingCell(row,k) !== null ? pricingCell(row,k) : k === 'paymentStatus' && downPaymentPaid(row.paymentMethod,row.paymentStatus)
      ? downPaymentPaid(row.paymentMethod,row.paymentStatus)
      : isRidePage && k === 'status' && row.status === 'CANCELLED' && rideCancelText(row) ? rideCancelText(row)
      : isRidePage && k === 'status' && row.status === 'REQUESTED' && page.startsWith('/customer') && row.slotStart && new Date(row.slotStart) <= new Date() ? 'Chưa được xác nhận, đã qua giờ hẹn' : human(row[k],k);
    if ((CLAMPED_KEYS[page] || []).includes(k) && typeof row[k] === 'string' && row[k].length > 120) {
      return `<span class="clamped-text" title="${escape(text)}">${escape(text)}</span>`;
    }
    return escape(text);
  };
  // The most rows the test-ride API returns (TestRideService.SCHEDULE_LIMIT and MINE_LIMIT): a full list may be cut, so the page says so.
  // The most rows each list asks the API for. The two staff queues grow by a page each time "Xem thêm" is pressed; the customer's own list is fixed.
  const RIDE_LIMITS={'/manager/test-rides':200,'/customer/test-rides':100,'/manager/installments':200,'/manager/orders':100};
  const PAGED=['/manager/test-rides','/manager/installments','/manager/orders'];
  let rowLimit=RIDE_LIMITS[page]||0;
  const showRideLimit=()=>{
    const max=RIDE_LIMITS[page];if(!max)return;
    let note=document.querySelector('#rideLimit');
    if(!note){note=document.createElement('p');note.id='rideLimit';note.className='muted';table.insertAdjacentElement('afterend',note)}
    const full=records.length>=(PAGED.includes(page)?rowLimit:max);
    note.hidden=!full;
    if(!full){note.textContent='';return}
    if(PAGED.includes(page)){
      note.innerHTML='';
      const text=document.createElement('span');text.textContent=`Đang hiện ${records.length} ${page==='/manager/installments'?'hồ sơ':page==='/manager/orders'?'đơn':'lịch'}. `;
      const more=document.createElement('button');more.type='button';more.className='table-action';more.textContent='Xem thêm';
      more.addEventListener('click',()=>{more.disabled=true;rowLimit=Math.min(rowLimit+RIDE_LIMITS[page],page==='/manager/orders'?2000:rowLimit+RIDE_LIMITS[page]);load()});if(page==='/manager/orders'&&rowLimit>=2000)more.replaceWith(document.createTextNode('Đã hiện tối đa 2000 đơn mới nhất: hãy dùng ô tìm kiếm để thu hẹp.'));
      note.append(text,more);
    }else{
      note.textContent=`Chỉ hiện ${max} lịch mới nhất của bạn.`;
    }
  };
  const renderTable = rows => {
    records=Array.isArray(rows)?rows:rows==null?[]:[rows];
    if(page==='/manager/customers')records=records.map(row=>({...row,customerName:[row.firstName,row.lastName].filter(Boolean).join(' ')||row.username})); loading.hidden=true; showRideLimit();
    if(!records.length){if(emptyText[page])empty.textContent=page==='/manager/installments'&&filterQuery.get('status')?'Không có hồ sơ nào ở trạng thái này.':page==='/manager/test-rides'&&(filterQuery.get('date')||filterQuery.get('status')||filterQuery.get('showroomId'))?'Không có lịch lái thử nào khớp bộ lọc.':page==='/manager/warranty'&&!filterQuery.get('status')?'Không có yêu cầu bảo hành nào đang chờ xử lý.':page==='/manager/warranty'&&filterQuery.get('status')!=='ALL'?'Không có yêu cầu nào ở trạng thái này.':emptyText[page];empty.hidden=false;table.hidden=true;return}
    empty.hidden=true;table.hidden=false;
    const available=[...new Set(records.flatMap(row=>Object.keys(row||{})))].filter(k=>!['items','variants','permissions','specification','addresses','category','images','shipment'].includes(k)||(k==='permissions'&&page==='/admin/roles'));
    const keys=(mode==='detail'?orderSummaryColumns:columnsForPage[page]||available.slice(0,9)).filter(k=>available.includes(k));
    const hasActions=records.some(row=>actionFor(row));
    table.querySelector('thead').innerHTML=`<tr>${keys.map(k=>`<th data-field="${escape(k)}">${escape(label(k))}</th>`).join('')}${hasActions?'<th>' + 'Thao tác' + '</th>':''}</tr>`;
    table.querySelector('tbody').innerHTML=records.map(row=>`<tr>${keys.map(k=>`<td data-field="${escape(k)}" data-label="${escape(label(k))}"${warrantyDate(row[k],k)?` data-iso="${escape(row[k])}"`:""}${valueText[k]&&typeof row[k]==="string"?` data-raw="${escape(row[k])}"`:""}>${cellHtml(row,k)}</td>`).join('')}${hasActions?`<td data-label="Thao tác">${actionFor(row)}</td>`:''}</tr>`).join('');
  };
  const renderFavorites = rows => {
    const list=Array.isArray(rows)?rows:[]; loading.hidden=true; empty.hidden=!!list.length; table.hidden=true;
    if(!list.length)return;
    const panel=document.querySelector('#data-panel'); panel.classList.add('favorite-panel');
    panel.innerHTML=`<div class="favorite-grid">${list.map(p=>{const image=p.images?.[0]||'/images/hero-fallback.svg';return `<article class="favorite-card"><a href="/product/${encodeURIComponent(p.slug)}"><img src="${escape(image)}" alt="${escape(p.name)}"><p class="eyebrow">${escape(p.category?.name||'KINETIC')}</p><h2>${escape(p.name)}</h2><p class="favorite-price">${escape(new Intl.NumberFormat('vi-VN').format(p.discountPrice||p.price))} ₫</p></a><div class="product-action"><a class="button compact ghost" href="/product/${encodeURIComponent(p.slug)}">${'Xem chi tiết'}</a><button class="table-action" data-action="remove-favorite" data-id="${p.id}">${'Bỏ yêu thích'}</button></div></article>`}).join('')}</div>`;
  };
  const renderPromotions=rows=>{promotions=Array.isArray(rows)?rows:[];const panel=document.querySelector('#promo-panel');if(!panel)return;panel.hidden=false;const tbl=document.querySelector('#promo-table');if(!promotions.length){tbl.querySelector('tbody').innerHTML='<tr><td>' + 'Chưa có chương trình.' + '</td></tr>';return}const keys=Object.keys(promotions[0]);tbl.querySelector('thead').innerHTML=`<tr>${keys.map(k=>`<th>${escape(label(k))}</th>`).join('')}<th>${'Thao tác'}</th></tr>`;tbl.querySelector('tbody').innerHTML=promotions.map(p=>`<tr>${keys.map(k=>`<td>${escape(human(p[k],k))}</td>`).join('')}<td><button class="table-action" data-action="promotion" data-id="${p.id}">${'Sửa ưu đãi'}</button></td></tr>`).join('')};
  const renderMetrics=data=>{if(!data||typeof data!=='object')return;const entries=Object.entries(data).filter(([k,v])=>typeof v==='number'&&!/id$/i.test(k));metrics.innerHTML=entries.map(([k,v])=>`<article class="metric"><small>${escape(label(k))}</small><b>${escape(human(v,k))}</b></article>`).join('')};
  // Bar chart of revenue per period, drawn as inline SVG (no library); the table below is its text equivalent.
  const renderRevenueChart=points=>{
    let panel=document.querySelector('#report-chart');
    if(!panel){panel=document.createElement('section');panel.id='report-chart';panel.className='data-panel report-chart';document.querySelector('#data-panel').before(panel)}
    if(!points.length||points.every(p=>!Number(p.revenue))){panel.innerHTML='<p class="eyebrow">Doanh thu</p><h2>' + 'Biểu đồ doanh thu' + '</h2><p>' + 'Chưa có doanh thu trong khoảng thời gian này.' + '</p>';return}
    const W=720,H=260,left=64,bottom=44,top=16,right=12,plotW=W-left-right,plotH=H-top-bottom;
    const max=Math.max(...points.map(p=>Number(p.revenue)||0));
    const step=Math.pow(10,Math.floor(Math.log10(max)));const niceMax=Math.ceil(max/step)*step;
    const slot=plotW/points.length,barW=Math.min(48,slot*0.64);
    const short=v=>v>=1e9?(v/1e9).toFixed(1).replace('.0','')+' ' + 'tỷ' + '':v>=1e6?(v/1e6).toFixed(1).replace('.0','')+' '+'tr':new Intl.NumberFormat('vi-VN').format(v);
    const grid=[0,0.5,1].map(t=>{const y=top+plotH*(1-t);return `<line x1="${left}" x2="${W-right}" y1="${y}" y2="${y}" class="grid"/><text x="${left-8}" y="${y+4}" text-anchor="end">${short(niceMax*t)}</text>`}).join('');
    const bars=points.map((p,i)=>{const v=Number(p.revenue)||0,h=plotH*v/niceMax,x=left+slot*i+(slot-barW)/2,y=top+plotH-h;
      const every=Math.ceil(points.length/12);
      return `<g><rect x="${x}" y="${y}" width="${barW}" height="${Math.max(h,0)}" rx="3"><title>${escape(p.label)}: ${escape(human(v,'revenue'))} (${p.orderCount} ${'đơn)'}</title></rect>${i%every===0?`<text x="${x+barW/2}" y="${H-bottom+18}" text-anchor="middle">${escape(String(p.label).slice(0,10))}</text>`:''}</g>`}).join('');
    const total=points.reduce((sum,p)=>sum+(Number(p.revenue)||0),0);
    panel.innerHTML=`<p class="eyebrow">Doanh thu</p><h2>${'Biểu đồ doanh thu'}</h2><svg viewBox="0 0 ${W} ${H}" class="revenue-chart" role="img" aria-label="${'Biểu đồ cột doanh thu theo kỳ, tổng'} ${escape(human(total,'revenue'))}">${grid}${bars}</svg>`;
  };
  const reportList=rows=>rows.length?`<ol class="report-list">${rows.map(r=>`<li><span><b>${escape(r.productName||'Sản phẩm')}</b><small>${escape(human(r.quantitySold,'quantitySold'))} ${'xe đã bán'}</small></span><strong>${escape(human(r.revenue,'revenue'))}</strong></li>`).join('')}</ol>`:'<p class="empty">' + 'Chưa có dữ liệu trong kỳ này.' + '</p>';
  const renderProfile=data=>{
    profile.hidden=false;
    const fields=['firstName','lastName','email','phoneNumber'];
    const profileLabels={firstName:'Họ',lastName:'Tên',email:'Email',phoneNumber:'Số điện thoại'};
    const profileInput=f=>{
      const value=escape(data[f]||'');
      if(f==='email')return `<input name="email" type="email" maxlength="255" autocomplete="email" value="${value}" required>`;
      if(f==='phoneNumber')return `<input name="phoneNumber" type="tel" autocomplete="tel" maxlength="11" pattern="0[0-9]{9,10}" placeholder="0901234567" title="Số điện thoại bắt đầu bằng 0, gồm 10 hoặc 11 chữ số" value="${value}">`;
      return `<input name="${f}" maxlength="100" autocomplete="${f==='firstName'?'given-name':'family-name'}" value="${value}"${data[f]?' required':''}>`;
    };
    profile.innerHTML=`<form id="profileForm"><p class="eyebrow">Thông tin tài khoản</p><div class="profile-grid">${fields.map(f=>`<label>${profileLabels[f]}${profileInput(f)}</label>`).join('')}<label id="profilePasswordRow" hidden>Mật khẩu hiện tại (để đổi email)<input name="currentPassword" type="password" autocomplete="current-password"></label></div><p class="muted">Thông tin này sẽ được tự điền khi đặt hàng. Bạn vẫn có thể đổi thông tin người nhận tại bước thanh toán.</p><p><button class="button compact">Lưu hồ sơ</button></p></form>`;
    const profileForm=profile.querySelector('form');
    const emailInput=profileForm.elements.email;
    const passwordRow=profileForm.querySelector('#profilePasswordRow');
    const passwordInput=passwordRow.querySelector('input');
    const syncPasswordRow=()=>{
      const changed=emailInput.value.trim().toLowerCase()!==(data.email||'').trim().toLowerCase();
      passwordRow.hidden=!changed;
      passwordInput.required=changed;
      if(!changed)passwordInput.value='';
    };
    emailInput.addEventListener('input',syncPasswordRow);
    profileForm.addEventListener('submit',async event=>{
      event.preventDefault();
      const button=profileForm.querySelector('button');
      button.disabled=true;
      try{
        const payload=Object.fromEntries(new FormData(profileForm));
        if(!payload.currentPassword)delete payload.currentPassword;
        const saved=await send('/api/v1/auth/profile','PUT',payload);
        Object.assign(data,saved);
        fields.forEach(field=>{
          if(profileForm.elements[field].value===payload[field])profileForm.elements[field].value=saved[field]||'';
        });
        tell('Hồ sơ đã được cập nhật.');
        syncPasswordRow();
      }catch(error){tell(error.message,true)}
      finally{button.disabled=false}
    });
  };

  // ---- order detail page -------------------------------------------------------------
  // Mirrors OrderServiceImpl.STATUS_TRANSITIONS: the steps staff may take from each status.
  // After PROCESSING, store-pickup orders wait in READY_FOR_PICKUP; home deliveries go through SHIPPED.
  const isPickup=order=>Boolean(order?.shipment?.pickupShowroom);
  let instalmentOf={};
  // Main branch behaviour: staff choose the status independently of payment.
  const orderSteps=order=>order?.status==='CANCELLED'?[]:['CONFIRMED','PROCESSING','SHIPPED','DELIVERED','CANCELLED'];
  // The last step reads "Đã nhận" when the customer collects the bike at the showroom.
  const stepText=(status,order)=>status==='DELIVERED'&&isPickup(order)?'Đã nhận':orderStatusText[status];
  const shipmentStatusText={PENDING:'Chưa chuẩn bị',PREPARING:'Đang chuẩn bị',SHIPPED:'Đã bàn giao vận chuyển',IN_TRANSIT:'Đang vận chuyển',DELIVERED:'Đã giao',RETURNED:'Hoàn trả'};
  const money=value=>window.KineticCart.money(value??0);
  const when=value=>value?new Date(value).toLocaleString('vi-VN'):'-';
  const detailPanel=(id,html)=>{
    let panel=document.querySelector('#'+id);
    if(!panel){panel=document.createElement('section');panel.id=id;panel.className='data-panel';panel.style.marginTop='20px';document.querySelector('.work-main').appendChild(panel);}
    panel.innerHTML=html;
    return panel;
  };
  const removePanel=id=>document.querySelector('#'+id)?.remove();
  // Staff cancellations need a reason, exactly like the customer's. Returns false when nothing was sent.
  // One place that asks staff for the reason of an order cancellation (also used for a returned shipment), so the dialog can be replaced in one go.
  // A blank answer is refused inside the dialog (it stays open with the message); null means cancelled: nothing is sent.
  const askCancelReason=(question,missing='Vui lòng nhập lý do hủy đơn hàng.')=>window.KineticDialog.prompt(question,{required:true,requiredMessage:missing,confirmLabel:'Xác nhận'});
  const changeOrderStatus=async(id,status)=>{
    const payload={status};
    if(status==='CANCELLED'){
      const reason=await askCancelReason('Lý do hủy đơn hàng');
      if(reason===null)return false;
      payload.reason=reason;
    }
    await send(`/api/v1/orders/${id}/status`,'PATCH',payload);
    return true;
  };
  const renderOrderItems=order=>{
    const items=order.items||[];
    if(!items.length){removePanel('orderItems');return}
    const unitsOf=item=>(item.units||[]).map(u=>`<small class="unit-numbers">${'Số khung'} ${escape(u.frameNumber)} ${'· Số máy'} ${escape(u.engineNumber)}</small>`).join('');
    const editable=canUpdate&&location.pathname.startsWith('/manager/orders/')&&order.status==='PENDING'&&order.paymentMethod==='PAY_LATER'&&order.paymentStatus==='PENDING'&&!(order.cancellationRequestedAt&&!order.cancellationReviewedAt);
    const qtyCell=item=>editable&&!(item.units||[]).length
      ?`<td><span class="qty-edit"><input type="number" min="1" max="10" value="${escape(item.quantity??1)}" data-qty-for="${item.id}" aria-label="Số lượng ${escape(item.productName||'')}"><button type="button" class="table-action" data-action="save-qty" data-order="${order.id}" data-item="${item.id}">Lưu</button></span></td>`
      :`<td>${escape(item.quantity??0)}</td>`;
    const rows=items.map(item=>`<tr><td>${escape(item.productName||'-')}${unitsOf(item)}</td><td>${escape(item.colorName||'-')}</td>${qtyCell(item)}<td>${escape(money(item.unitPrice))}</td><td>${escape(money(item.lineTotal))}</td></tr>`).join('');
    detailPanel('orderItems',`<h2>${'Xe trong đơn hàng'}</h2><div class="table-scroll"><table><thead><tr><th>${'Xe'}</th><th>${'Màu'}</th><th>${'Số lượng'}</th><th>${'Đơn giá'}</th><th>${'Thành tiền'}</th></tr></thead><tbody>${rows}</tbody></table></div>`);
  };
  document.addEventListener('click',async e=>{
    const b=e.target.closest('[data-action="save-qty"]');if(!b)return;
    const input=document.querySelector('[data-qty-for="'+b.dataset.item+'"]');
    const qty=Number(input?.value);
    if(!Number.isInteger(qty)||qty<1||qty>10){tell('Số lượng mỗi xe phải từ 1 đến 10.',true);return}
    b.disabled=true;
    try{await send('/api/v1/orders/'+b.dataset.order+'/items/'+b.dataset.item,'PATCH',{quantity:qty});tell('Đã cập nhật số lượng, tồn kho và tổng tiền của đơn.');await load()}
    catch(err){tell(err.message,true)}finally{b.disabled=false}
  });
  const renderPricing=order=>{
    const line=(name,value)=>`<tr><td>${name}</td><td data-price="${escape(name)}">${escape(value)}</td></tr>`;
    const lines=[line('Tạm tính',money(order.subtotal))];
    if(order.includeRegistrationService)lines.push(line('Dịch vụ đăng ký xe',money(order.registrationFee)));
    if(Number(order.shippingFee)>0)lines.push(line('Phí giao hàng',money(order.shippingFee)));
    if(Number(order.discountAmount)>0)lines.push(line('Giảm giá','−'+money(order.discountAmount)));
    lines.push(line('<strong>' + 'Tổng cộng' + '</strong>',money(order.totalAmount)));
    const payment=`${valueText.paymentMethod[order.paymentMethod]||order.paymentMethod||'-'} · ${refundText(order.paymentStatus,order.status)||downPaymentPaid(order.paymentMethod,order.paymentStatus)||valueText.paymentStatus[order.paymentStatus]||order.paymentStatus||'Chưa có giao dịch'}`;
    detailPanel('orderPricing',`<h2>${'Giá và thanh toán'}</h2><div class="table-scroll"><table><tbody>${lines.join('')}</tbody></table></div><p><strong>${'Thanh toán:'}</strong> ${escape(payment)}</p>${order.notes?`<p><strong>${'Ghi chú:'}</strong> ${escape(order.notes)}</p>`:''}`);
  };
  // Order timeline (Task 3). Only three moments are stored: the order date, when it was handed to delivery
  // and when it arrived; the other steps show no time rather than an invented one. A cancelled order
  // keeps the steps it had reached and ends in a "cancelled" step with the reason.
  const timelineFor=order=>['PENDING','CONFIRMED','PROCESSING',isPickup(order)?'READY_FOR_PICKUP':'SHIPPED','DELIVERED'];
  const stamp=iso=>iso?new Date(iso).toLocaleString('vi-VN',{day:'2-digit',month:'2-digit',year:'numeric',hour:'2-digit',minute:'2-digit'}):'';
  const renderTimeline=order=>{
    const cancelled=order.status==='CANCELLED';
    const timelineSteps=timelineFor(order);
    const reached=timelineSteps.indexOf(cancelled?(order.cancellationRequestedFromStatus||'PENDING'):order.status);
    const shipment=order.shipment||{};
    const times={PENDING:order.createdAt,SHIPPED:shipment.shippedAt,DELIVERED:shipment.deliveredAt};
    const items=timelineSteps.map((step,index)=>{
      const state=index<reached||(index===reached&&(step==='DELIVERED'||cancelled))?'done':index===reached?'current':'todo';
      // the current step has no time of its own unless it is one of the three above: show when the order last changed
      const time=times[step]||(state==='current'?order.updatedAt:'');
      return `<li class="${state}"${state==='current'?' aria-current="step"':''}><span class="dot"></span><div><b>${escape(stepText(step,order))}</b>${time?`<small>${escape(stamp(time))}</small>`:''}</div></li>`;
    });
    if(cancelled){
      items.push(`<li class="cancelled" aria-current="step"><span class="dot"></span><div><b>${escape(orderStatusText.CANCELLED)}</b>${order.cancellationRequestedAt?`<small>${escape(stamp(order.cancellationRequestedAt))}</small>`:''}${order.cancellationReason?`<small>${'Lý do:'} ${escape(cancelReasonText(order.cancellationReason))}</small>`:''}</div></li>`);
    }
    detailPanel('orderTimeline',`<h2>${'Tiến trình đơn hàng'}</h2><ol class="timeline">${items.join('')}</ol>`);
  };
  const renderDelivery=shipment=>{
    if(!shipment){removePanel('shipmentDetails');return}
    const status=shipmentStatusText[shipment.shipmentStatus]||shipment.shipmentStatus||'-';
    detailPanel('shipmentDetails',`<h2>${'Thông tin nhận hàng'}</h2><p><strong>${'Hình thức:'}</strong> ${shipment.pickupShowroom?'Nhận tại cửa hàng':'Giao hàng tại nhà'}</p><p><strong>${'Người nhận:'}</strong> ${escape(shipment.recipientName)} · ${escape(shipment.phoneNumber)}</p><p><strong>${'Địa chỉ:'}</strong> ${escape(shipment.shippingAddress)}</p><p><strong>${'Giao nhận:'}</strong> ${escape(status)}${shipment.trackingNumber?` ${'· Mã vận đơn'} ${escape(shipment.trackingNumber)}`:''}</p>${shipment.shippedAt?`<p><strong>${'Bàn giao vận chuyển:'}</strong> ${escape(when(shipment.shippedAt))}</p>`:''}${shipment.deliveredAt?`<p><strong>${'Đã giao lúc:'}</strong> ${escape(when(shipment.deliveredAt))}</p>`:''}`);
  };
  // Main-style status selection and shipment updates.
  const renderBulkReview=order=>{
    if(!page.startsWith('/manager/orders/'))return;
    const review=bulkReviews[order.id];
    if(!review){removePanel('bulkReview');return}
    detailPanel('bulkReview',`<h2>Xác minh mua số lượng lớn</h2>${bulkReviewHtml(order.id)}<p>Tổng xe cùng tài khoản hoặc số điện thoại trong 24 giờ gần nhất, không tính đơn đã hủy. Cảnh báo chỉ để kiểm tra, không chặn đơn hàng.</p>${review.verified?`<p>Đã xác minh bởi ${escape(review.verifiedBy)} lúc ${escape(when(review.verifiedAt))}.</p>`:canUpdate?`<button class="button compact" data-action="verify-bulk" data-id="${order.id}">Đánh dấu đã xác minh</button>`:''}`);
  };
  const renderManagerControls=order=>{
    if(!page.startsWith('/manager/orders/')){return}
    const steps=orderSteps(order);
    const shipment=order.shipment;
    const canShip=shipment&&order.status!=='CANCELLED';
    if(!steps.length&&!canShip){removePanel('orderManage');return}
    const stepForm=steps.length?`<form id="orderStatusForm" class="flow-form"><label>${'Chuyển đơn sang'}<select name="status">${steps.map(s=>`<option value="${s}">${escape(stepText(s,order))}</option>`).join('')}</select></label><button class="button compact">${'Cập nhật trạng thái'}</button></form>`:'';
    const shipForm=canShip?`<form id="shipmentForm" class="flow-form"><label>${'Trạng thái giao nhận'}<select name="shipmentStatus">${Object.keys(shipmentStatusText).map(s=>`<option value="${s}"${s===shipment.shipmentStatus?' selected':''}>${escape(shipmentStatusText[s])}</option>`).join('')}</select></label><label>${'Mã vận đơn'}<input name="trackingNumber" value="${escape(shipment.trackingNumber||'')}" maxlength="100"></label><button class="button compact">${'Lưu giao nhận'}</button></form>`:'';
    const panel=detailPanel('orderManage',`<h2>${'Xử lý đơn hàng'}</h2><div class="profile-grid">${stepForm}${shipForm}</div>`);
    panel.querySelector('#orderStatusForm')?.addEventListener('submit',async e=>{
      e.preventDefault();
      try{if(await changeOrderStatus(order.id,new FormData(e.target).get('status'))){tell('Trạng thái đơn hàng đã cập nhật.');await load()}}catch(err){tell(err.message,true)}
    });
    panel.querySelector('#shipmentForm')?.addEventListener('submit',async e=>{
      e.preventDefault();
      const form=new FormData(e.target);
      const body={shipmentStatus:form.get('shipmentStatus'),trackingNumber:form.get('trackingNumber')};
      try{await send(`/api/v1/manager/orders/${order.id}/shipment`,'PATCH',body);tell('Đã cập nhật thông tin giao nhận.');await load()}catch(err){tell(err.message,true)}
    });
  };
  // A waiting pickup order shows the day the store keeps the bike until; staff can move it when the customer reschedules.
  const toLocalInput=iso=>{const d=new Date(iso);d.setMinutes(d.getMinutes()-d.getTimezoneOffset());return d.toISOString().slice(0,16)};
  const renderPickupDeadline=order=>{
    if(order?.status!=='READY_FOR_PICKUP'||!order.pickupDeadlineAt){removePanel('pickupDeadline');return}
    const staff=page.startsWith('/manager/orders/');
    const form=staff?`<form id="pickupDeadlineForm" class="flow-form"><label>${'Đổi hạn giữ xe (khi khách hẹn lại)'}<input type="datetime-local" name="pickupDeadlineAt" value="${escape(toLocalInput(order.pickupDeadlineAt))}" required></label><button class="button compact">${'Lưu hạn giữ xe'}</button></form>`:'';
    const panel=detailPanel('pickupDeadline',`<h2>${'Hạn giữ xe'}</h2><p>${'Xe đã sẵn sàng. Cửa hàng giữ xe cho đến'} <strong>${escape(when(order.pickupDeadlineAt))}</strong>.${staff?' ' + 'Chỉ hủy được đơn sau thời điểm này.' + '':' ' + 'Cần đổi lịch lấy xe, vui lòng liên hệ cửa hàng.' + ''}</p>${form}`);
    panel.querySelector('#pickupDeadlineForm')?.addEventListener('submit',async e=>{
      e.preventDefault();
      const value=new FormData(e.target).get('pickupDeadlineAt');
      try{await send(`/api/v1/manager/orders/${order.id}/pickup-deadline`,'PATCH',{pickupDeadlineAt:value.length===16?value+':00':value});tell('Đã cập nhật hạn giữ xe.');await load()}catch(err){tell(err.message,true)}
    });
  };
  // V18: frame and engine number of every vehicle, entered by staff before the bike is handed over.
  const renderUnitsForm=order=>{
    const tracked=(order.items||[]).filter(item=>item.requiresUnitNumbers);
    const open=['PROCESSING','READY_FOR_PICKUP','SHIPPED','DELIVERED'].includes(order.status);
    if(!page.startsWith('/manager/orders/')||!tracked.length||!open){removePanel('orderUnits');return}
    // once the bike is delivered the numbers are fixed (the warranty book depends on them): shown, not editable
    const unitsLocked=order.status==='DELIVERED';
    const blocks=tracked.map(item=>{
      const rows=Array.from({length:item.quantity||0},(_,i)=>{
        const unit=(item.units||[])[i]||{};
        return `<div class="unit-row"><span>${`Xe ${i+1}`}</span><input name="frame" placeholder="${'Số khung'}" value="${escape(unit.frameNumber||'')}" maxlength="30" autocomplete="off"${unitsLocked?' disabled':''}><input name="engine" placeholder="${'Số máy'}" value="${escape(unit.engineNumber||'')}" maxlength="30" autocomplete="off"${unitsLocked?' disabled':''}></div>`;
      }).join('');
      return `<fieldset data-item="${item.id}"><legend>${escape(item.productName||'Xe')}${item.colorName?' · '+escape(item.colorName):''}</legend>${rows}</fieldset>`;
    }).join('');
    const panel=detailPanel('orderUnits',`<h2>${'Số khung, số máy'}</h2><p class="muted">${'Nhập cho từng xe trước khi bàn giao. Cần đủ mới bấm được'} "${isPickup(order)?'Đã nhận':'Đang giao'}"${': xe phải có số trước khi rời cửa hàng. Số khung không trùng với xe nào khác.'}</p><form id="unitsForm" class="flow-form">${blocks}<button class="button compact"${unitsLocked?' disabled':''}>${'Lưu số khung, số máy'}</button>${unitsLocked?`<small class="muted">${'Đơn đã giao: số khung, số máy không sửa được nữa.'}</small>`:''}</form>`);
    panel.querySelector('#unitsForm').addEventListener('submit',async e=>{
      e.preventDefault();
      const units=[];
      e.target.querySelectorAll('fieldset').forEach(set=>set.querySelectorAll('.unit-row').forEach(row=>{
        const frameNumber=row.querySelector('[name=frame]').value.trim(),engineNumber=row.querySelector('[name=engine]').value.trim();
        if(frameNumber||engineNumber)units.push({orderItemId:Number(set.dataset.item),frameNumber,engineNumber});
      }));
      try{await send(`/api/v1/manager/orders/${order.id}/units`,'PUT',{units});tell('Đã lưu số khung, số máy.');await load()}catch(err){tell(err.message,true)}
    });
  };
  const renderCancellation=order=>{
    let panel=document.querySelector('#cancellationDetails');
    if(order?.status!=='CANCELLED'||!order.cancellationReason){panel?.remove();return;}
    if(!panel){panel=document.createElement('section');panel.id='cancellationDetails';panel.className='data-panel';panel.style.marginTop='20px';document.querySelector('.work-main').appendChild(panel);}
    panel.innerHTML=`<h2>${'Thông tin hủy đơn'}</h2><p><strong>${'Lý do:'}</strong> ${escape(cancelReasonText(order.cancellationReason))}</p>${order.cancellationRequestedAt?`<p><strong>${'Thời điểm hủy:'}</strong> ${escape(new Date(order.cancellationRequestedAt).toLocaleString('vi-VN'))}</p>`:''}`;
  };
  // V27: the sales receipt (provisional until the bike is handed over) and the warranty card of a delivered order, as PDF. documents.js does the download.
  const renderDocuments=order=>{
    if(!order||order.status==='CANCELLED'||!order.id){removePanel('orderDocuments');return}
    const delivered=order.status==='DELIVERED';
    const items=order.items||[];
    const numbered=items.some(item=>(item.units||[]).length);
    // a bike that needs frame and engine numbers but has none yet is a gap staff can fill; an order with no such bike (parts, accessories) simply has no card
    const missingNumbers=items.some(item=>item.requiresUnitNumbers&&!(item.units||[]).length);
    const note=delivered?(numbered?'':missingNumbers?'Đơn này chưa có số khung xe nên chưa có phiếu bảo hành.':'Đơn này không có xe cần phiếu bảo hành.'):'Phiếu bảo hành có sau khi xe được bàn giao.';
    const staff=page.startsWith("/manager");const langAttr='';const picker='';
    const resend=staff&&canUpdate&&delivered?`<div class="product-action"><button type="button" class="table-action" id="resendDocuments">${'Gửi lại email phiếu'}</button></div><p class="muted">${'Email gửi lại có cùng nội dung với email đã gửi khi giao xe.'}</p>`:'';
    const docsPanel=detailPanel('orderDocuments',`<h2>${'Phiếu bán hàng và phiếu bảo hành'}</h2><p class="muted">${'Phiếu bán hàng là chứng từ của cửa hàng, không phải hóa đơn điện tử theo quy định của pháp luật về thuế.'}</p>${picker}<div class="product-action"><button type="button" class="table-action"${langAttr} data-doc-url="/api/v1/orders/${order.id}/receipt" data-doc-name="receipt.pdf">${delivered?'Tải phiếu bán hàng':'Tải phiếu tạm tính'}</button>${delivered&&numbered?`<button type="button" class="table-action"${langAttr} data-doc-url="/api/v1/orders/${order.id}/warranty-card" data-doc-name="warranty-card.pdf">${'Tải phiếu bảo hành'}</button>`:''}</div>${note?`<p class="muted">${note}</p>`:''}${resend}`);
    // the first email is never retried (mail server down, queue full) and a guest cannot download the PDFs, so staff can send it again
    docsPanel.querySelector('#resendDocuments')?.addEventListener('click',async e=>{const b=e.currentTarget;const label=b.textContent;b.disabled=true;b.textContent='Đang gửi…';try{const done=await send('/api/v1/orders/'+order.id+'/documents/email','POST');tell(done?.message||'Đã gửi email phiếu.')}catch(err){tell(err.message,true)}finally{b.disabled=false;b.textContent=label}});
  };
  // ---- list filters (V5) ---------------------------------------------------------------
  // The manager's payment and customer lists filter on the server; the bar below only builds the query string.
  const paymentStatusOptions=[['','Mọi trạng thái'],['PENDING','Chờ thanh toán'],['PAID','Đã thanh toán'],['FAILED','Thất bại'],['CANCELLED','Đã hủy'],['REFUNDED','Đã hoàn tiền']];
  const paymentMethodOptions=[['','Mọi phương thức'],['PAY_LATER','Thanh toán khi nhận xe'],['VNPAY','VNPay'],['INSTALLMENT','Trả góp (mô phỏng)']];
  // "Hết hàng" is none left, "Sắp hết" is 3 or fewer. A product with colours can still have one colour sold out,
  // so the exact colour is shown in the stock editor.
  const LOW_STOCK=3;
  const stockStatus=n=>n<=0?'OUT':n<=LOW_STOCK?'LOW':'OK';
  const stockStatusText={OUT:'Hết hàng',LOW:'Sắp hết',OK:'Còn hàng'};
  const stockFilter=()=>[{name:'stockStatus',client:true,options:[['','Mọi tình trạng'],['OUT','Hết hàng'],['LOW','Sắp hết (còn 3 xe trở xuống)'],['OK','Còn hàng']],label:'Tình trạng kho'}];
  const filterBars={
    '/manager/orders':[{name:'search',placeholder:'Tìm mã đơn, email, người nhận, số khung hoặc số máy',label:'Tìm kiếm'}],
    '/manager/payments':[{name:'paymentStatus',options:paymentStatusOptions,label:'Trạng thái thanh toán'},{name:'paymentMethod',options:paymentMethodOptions,label:'Phương thức thanh toán'},{name:'search',placeholder:'Tìm mã đơn, email, người nhận hoặc mã giao dịch',label:'Tìm kiếm'}],
    '/customer/payments':[{name:'paymentStatus',client:true,options:paymentStatusOptions,label:'Trạng thái thanh toán'}],
    '/manager/inventory':stockFilter(),'/manager/products':stockFilter(),'/admin/inventory':stockFilter(),'/admin/products':stockFilter(),
    '/manager/warranty':[{name:'status',options:[['','Đang chờ xử lý'],...Object.entries(warrantyStatusText),['ALL','Tất cả']],label:'Trạng thái'}],
    '/manager/test-rides':[{name:'status',options:[['','Đang chờ xử lý'],...Object.entries(rideStatusText),['ALL','Tất cả']],label:'Trạng thái'},{name:'date',type:'date',label:'Ngày'},{name:'showroomId',options:[['','Mọi cửa hàng']],label:'Cửa hàng'}],
    '/manager/installments':[{name:'status',options:[['','Chờ duyệt'],['APPROVED','Đã duyệt'],['REJECTED','Bị từ chối'],['CANCELLED','Đã hủy'],['ALL','Tất cả']],label:'Trạng thái'}],
    '/admin/accounts':[{name:'q',placeholder:'Tìm theo tên, email hoặc tên đăng nhập',label:'Tìm kiếm'}],
    '/manager/customers':[{name:'search',placeholder:'Tìm theo tên, email hoặc tài khoản',label:'Tìm kiếm'}],
    '/manager/reports':[{name:'period',options:[['day','Theo ngày'],['month','Theo tháng'],['quarter','Theo quý'],['year','Theo năm']],label:'Gộp theo'},{name:'from',type:'date',label:'Từ ngày'},{name:'to',type:'date',label:'Đến ngày'}]
  };
  const filterQuery=new URLSearchParams();
  // The warranty queue is read one page at a time (V20): the API takes page and size and answers with that page only.
  const WARRANTY_PAGE_SIZE=25;
  if(page==='/manager/warranty')filterQuery.set('size',String(WARRANTY_PAGE_SIZE));
  const renderWarrantyPager=rows=>{
    if(page!=='/manager/warranty')return;
    const holder=document.querySelector('#data-panel');
    if(!holder)return;
    // the server says whether another page follows (X-Has-Next), so the last page never leads to an empty one
    const current=Number(filterQuery.get('page')||0),more=lastHasNext==='true';
    let bar=document.querySelector('#warrantyPager');
    if(current===0&&!more){bar?.remove();return}
    if(!bar){
      bar=document.createElement('p');bar.id='warrantyPager';bar.className='dialog-actions';holder.appendChild(bar);
      bar.addEventListener('click',e=>{
        const b=e.target.closest('[data-page-step]');if(!b||b.disabled)return;
        const next=Math.max(0,Number(filterQuery.get('page')||0)+Number(b.dataset.pageStep));
        if(next)filterQuery.set('page',String(next));else filterQuery.delete('page');
        load();
      });
    }
    bar.innerHTML=`<button type="button" class="button compact ghost" data-page-step="-1" ${current===0?'disabled':''}>${'Trang trước'}</button> <span>${`Trang ${current+1}`}</span> <button type="button" class="button compact ghost" data-page-step="1" ${more?'':'disabled'}>${'Trang sau'}</button>`;
  };
  const clientQuery={};
  // Rows get a readable stock status; client-side filters then keep only the rows that match.
  const clientFiltered=rows=>{
    if(!Array.isArray(rows))return rows;
    let out=rows.map(r=>r&&typeof r==='object'&&'stockQuantity' in r?{...r,stockStatus:stockStatusText[stockStatus(Number(r.stockQuantity)||0)],_stock:stockStatus(Number(r.stockQuantity)||0)}:r);
    for(const [name,value] of Object.entries(clientQuery)){
      out=out.filter(r=>name==='stockStatus'?r._stock===value:String(r[name])===value);
    }
    return out;
  };
  const withFilters=url=>{const query=new URLSearchParams(filterQuery);if(PAGED.includes(page))query.set('limit',rowLimit);return query.toString()?url+(url.includes('?')?'&':'?')+query:url};
  const setupFilters=()=>{
    const bar=document.querySelector('#filters'),fields=filterBars[page];
    if(!bar||!fields)return;
    bar.innerHTML=fields.map(f=>f.options
      ?`<label>${escape(f.label)}<select name="${f.name}">${f.options.map(([v,optText])=>`<option value="${v}">${escape(optText)}</option>`).join('')}</select></label>`
      :`<label>${escape(f.label)}<input type="${f.type||'search'}" name="${f.name}" placeholder="${escape(f.placeholder||'')}" autocomplete="off"></label>`).join('')+'<button type="button" class="button compact ghost" id="clearFilters">' + 'Xóa bộ lọc' + '</button>';
    bar.hidden=false;
    let timer;
    const apply=()=>{
      filterQuery.delete('page');
      for(const f of fields){const v=bar.querySelector(`[name="${f.name}"]`).value.trim();if(f.client){if(v)clientQuery[f.name]=v;else delete clientQuery[f.name]}else if(v)filterQuery.set(f.name,v);else filterQuery.delete(f.name)}
      load();
    };
    bar.addEventListener('change',apply);
    bar.addEventListener('input',e=>{if(e.target.type==='search'){clearTimeout(timer);timer=setTimeout(apply,300)}});
    bar.querySelector('#clearFilters').addEventListener('click',()=>{bar.querySelectorAll('input').forEach(el=>el.value='');bar.querySelectorAll('select').forEach(el=>el.selectedIndex=0);apply()});
  };
  // Typing in a search box starts several requests; only the newest one may draw, or a slow earlier answer would replace it.
  let loadSeq=0;
  const load=async()=>{if(!api){loading.hidden=true;empty.hidden=true;return}const seq=++loadSeq;loading.hidden=false;empty.hidden=true;try{const data=await get(withFilters(api));if(seq!==loadSeq)return;if(page==='/manager/orders'||page.startsWith('/manager/orders/')){bulkReviews=await get('/api/v1/manager/orders/bulk-reviews');if(seq!==loadSeq)return;}if(page==='/customer/orders')instalmentOf=await get('/api/v1/installments/mine').then(list=>Object.fromEntries((list||[]).map(a=>[a.orderId,a])),()=>({}));if(secondaryApi)renderPromotions(await get(secondaryApi));if(mode==='dashboard'){renderMetrics(data);if(page==='/manager/reports'){document.querySelector('#panel-title').textContent='Doanh thu theo kỳ';renderTable(data?.breakdown||[]);renderRevenueChart(data?.breakdown||[]);let extra=document.querySelector('#report-products');if(!extra){extra=document.createElement('section');extra.id='report-products';extra.className='data-panel report-products';document.querySelector('.work-main').appendChild(extra)}extra.innerHTML=`<div class="report-columns"><div><p class="eyebrow">${'Sản phẩm'}</p><h2>${'Sản phẩm bán chạy'}</h2>${reportList(data?.topProducts||[])}</div><div><p class="eyebrow">${'Tồn kho'}</p><h2>${'Sản phẩm bán chậm'}</h2>${reportList(data?.slowProducts||[])}</div></div>`;return}const rows=page==='/admin'?(data?.auditLogs||[]):page==='/manager'?(data?.recentOrders||[]):data;document.querySelector('#panel-title').textContent=page==='/admin'?'Nhật ký hoạt động gần đây':'Đơn hàng gần đây';renderTable(Array.isArray(rows)?rows:[])}else if(mode==='profile'){loading.hidden=true;renderProfile(data||{});renderTable([])}else if(mode==='detail'){document.querySelector('#panel-title').textContent='Thông tin đơn hàng';renderTable([data]);renderTimeline(data);renderOrderItems(data);renderPricing(data);renderDelivery(data.shipment);renderManagerControls(data);renderBulkReview(data);renderUnitsForm(data);renderPickupDeadline(data);renderCancellation(data);renderDocuments(data)}else if(page==='/favorites'){document.querySelector('#panel-title').textContent='Xe bạn đã lưu';renderFavorites(data)}else{document.querySelector('#panel-title').textContent=mode==='inventory'?'Danh mục xe và tồn kho':mode==='pricing'?'Quy tắc giá hiện hành':'Danh sách';
// the last row of the last page was just moved on: step back one page instead of showing an empty table
const pageNow=Number(filterQuery.get('page')||0);
if(page==='/manager/warranty'&&Array.isArray(data)&&!data.length&&pageNow>0){if(pageNow>1)filterQuery.set('page',String(pageNow-1));else filterQuery.delete('page');return load()}
renderTable(clientFiltered(data));renderWarrantyPager(data)}}catch(err){loading.hidden=true;document.querySelector('#warrantyPager')?.remove();tell(err.message,true)}};
  // V28: "Export to Excel" asks the server for the same list as the table on screen (the filters in the bar are sent along); documents.js saves the file
  const exportButton=document.querySelector('#export-excel');
  if(exportButton&&body.dataset.canExport==='true'&&window.KineticDocuments){
    exportButton.hidden=false;
    exportButton.addEventListener('click',async()=>{
      if(exportButton.disabled)return;
      const isReport=page==='/manager/reports',label=exportButton.textContent;
      exportButton.disabled=true;exportButton.textContent='Đang tạo tệp Excel…';
      try{
        await window.KineticDocuments.download(withFilters(isReport?'/api/v1/manager/revenue-report/export':'/api/v1/manager/orders/export'),isReport?'revenue-report.xlsx':'orders.xlsx',{accept:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet, application/json',failure:'Không xuất được tệp Excel. Vui lòng thử lại.'});
        tell('Đã tải tệp Excel.');
      }catch(err){tell(err.message,true)}finally{exportButton.disabled=false;exportButton.textContent=label}
    });
  }
  document.querySelector('#refresh')?.addEventListener('click',load);document.querySelector('#logout')?.addEventListener('click',async()=>{try{await send('/api/v1/auth/logout','POST')}finally{location.href='/'}});
  table?.addEventListener('click',async e=>{const b=e.target.closest('[data-action]');if(!b)return;const id=b.dataset.id;try{if(b.dataset.action==='pay-vnpay'){b.disabled=true;try{const payment=await send('/api/v1/payments/vnpay/create','POST',{orderId:Number(id)});location.href=payment.paymentUrl}finally{b.disabled=false}return}if(b.dataset.action==='confirm-payment')await send(`/api/v1/manager/payments/${id}/confirm`,'PATCH',{});else if(b.dataset.action==='refund-payment'){const note=await window.KineticDialog.prompt('Ghi chú hoàn tiền (mã giao dịch hoàn, ngày chuyển...)');if(note===null)return;await send(`/api/v1/manager/payments/${id}/refund`,'PATCH',{note})}else if(b.dataset.action==='stock'){if(b.dataset.slug&&window.KineticStock){const detail=await get(`/api/v1/products/${encodeURIComponent(b.dataset.slug)}`);if((detail.variants||[]).length){await window.KineticStock.open(detail,send,tell);await load();return}}const quantityAnswer=await window.KineticDialog.prompt('Nhập số lượng tồn kho mới',{initial:b.dataset.stock,multiline:false,inputMode:'numeric'});if(quantityAnswer===null||!quantityAnswer.trim())return;const stockQuantity=Number(quantityAnswer);if(!Number.isInteger(stockQuantity)||stockQuantity<0)return;const note=await window.KineticDialog.prompt('Lý do thay đổi (có thể để trống)');if(note===null)return;await send(`/api/v1/manager/products/${id}/stock`,'PATCH',{stockQuantity,note:note.trim()})}else if(b.dataset.action==='stock-history'){await window.KineticStock.history({id:Number(id),name:b.dataset.name||''});return}else if(b.dataset.action==='account-status'){const status=b.dataset.status==='ACTIVE'?'INACTIVE':'ACTIVE';await send(`/api/v1/admin/accounts/${id}/status`,'PATCH',{status})}else if(b.dataset.action==='pricing'){const code=b.dataset.code||'';const answer=await window.KineticDialog.prompt(pricingPrompt(code),{initial:b.dataset.amount,multiline:false,inputMode:'decimal'});if(answer===null||!answer.trim())return;const amount=pricingAmount(code,answer);if(amount===null){tell('Giá trị không hợp lệ.',true);return}await send(`/api/v1/admin/pricing-rules/${id}`,'PATCH',{amount,status:b.dataset.status})}else if(b.dataset.action==='pricing-status'){if(!await window.KineticDialog.confirm(b.dataset.status==='INACTIVE'?'Bật lại kỳ hạn này cho khách?':'Ngừng kỳ hạn này? Khách sẽ không chọn được kỳ hạn này nữa.',{confirmLabel:b.dataset.status==='INACTIVE'?'Bật lại':'Ngừng',danger:b.dataset.status!=='INACTIVE'}))return;await send(`/api/v1/admin/pricing-rules/${id}`,'PATCH',{amount:Number(b.dataset.amount),status:b.dataset.status==='INACTIVE'?'ACTIVE':'INACTIVE'})}else if(b.dataset.action==='support-status'){const note=await window.KineticDialog.prompt('Ghi chú xử lý (có thể để trống)');if(note===null)return;await send(`/api/v1/manager/support-requests/${id}`,'PATCH',{status:b.dataset.status,staffNote:note})}else if(b.dataset.action==='read')await send(`/api/v1/notifications/${id}/read`,'PATCH',{});else if(b.dataset.action==='cancel-order'){const reason=await askCancelReason('Lý do hủy đơn hàng');if(reason===null)return;await send(`/api/v1/orders/${id}/cancellation-request`,'POST',{reason});tell('Đã hủy đơn hàng.');await load();return}else if(b.dataset.action==='remove-favorite')await send(`/api/v1/favorites/${id}`,'DELETE');else return;tell('Đã cập nhật dữ liệu.');await load()}catch(err){tell(err.message,true)}});
  document.addEventListener('click',async event=>{
    const button=event.target.closest('[data-action="verify-bulk"]');
    if(!button)return;
    if(!await window.KineticDialog.confirm('Bạn đã liên hệ khách và xác minh nhu cầu mua xe của đơn này?'))return;
    button.disabled=true;
    try{await send(`/api/v1/manager/orders/bulk-reviews/${button.dataset.id}/verify`,'PATCH');tell('Đã ghi nhận xác minh.');await load()}
    catch(error){tell(error.message,true);button.disabled=false}
  });
  table?.addEventListener('change',async e=>{const s=e.target.closest('[data-action="order-status"]');if(!s||!s.value)return;try{if(await changeOrderStatus(s.dataset.id,s.value))tell('Trạng thái đơn hàng đã cập nhật.');await load()}catch(err){tell(err.message,true)}});
  // Guest orders are attached only after the customer proves they own the account email with an OTP.
  const linkButton=document.querySelector('#link-guest-orders');
  if(page==='/customer/orders'&&linkButton){
    linkButton.hidden=false;
    linkButton.addEventListener('click',async()=>{
      linkButton.disabled=true;
      try{
        const profile=await get('/api/v1/auth/profile');
        const email=profile?.email;
        if(!email){tell('Tài khoản chưa có email để xác minh.',true);return}
        if(!await window.KineticDialog.confirm(`${'Hệ thống sẽ gửi mã xác minh tới'} ${email} ${'để tìm các đơn bạn đã đặt bằng email này khi chưa đăng nhập. Tiếp tục?'}`,{confirmLabel:'Tiếp tục'}))return;
        let sent;
        try{sent=await send('/api/v1/orders/email-verification/send','POST',{email})}
        catch(err){tell(err.status===429&&err.message?err.message:'Chưa gửi được mã xác minh qua email. Vui lòng thử lại sau hoặc liên hệ cửa hàng.',true);return}
        const code=await window.KineticDialog.prompt(`${'Nhập mã gồm 6 chữ số đã gửi tới'} ${email}`,{multiline:false,inputMode:'numeric',max:6});
        if(code===null)return;
        if(!/^\d{6}$/.test(code.trim())){tell('Mã xác minh gồm 6 chữ số.',true);return}
        await send('/api/v1/orders/email-verification/verify','POST',{verificationSessionId:sent.verificationSessionId,code:code.trim()});
        const result=await send('/api/v1/orders/guest-orders/link','POST',{emailVerificationSessionId:sent.verificationSessionId});
        tell(result.linkedOrders?`${'Đã liên kết'} ${result.linkedOrders} ${'đơn hàng vào tài khoản.'}`:'Không tìm thấy đơn nào đặt bằng email này khi chưa đăng nhập.');
        await load();
      }catch(err){tell(err.message,true)}
      finally{linkButton.disabled=false}
    });
  }
  // V23: the menu shows how many test-ride requests wait for a confirmation: nobody else tells the staff, and the timer closes a request nobody opened
  const rideMenu=document.querySelector('.work-sidebar a[href="/manager/test-rides"]');
  if(rideMenu){const showWaiting=()=>fetch('/api/v1/manager/test-rides/backlog',{credentials:'same-origin',headers:{Accept:'application/json'}}).then(r=>r.ok?r.json():null).then(c=>{window.rideBacklog=c;window.dispatchEvent(new CustomEvent('testride:backlog',{detail:c}));rideMenu.querySelector('.menu-badge')?.remove();const n=c?c.pending:0;if(n>0){const b=document.createElement('span');b.className='menu-badge';b.textContent=n>99?'99+':String(n);b.title=`${n} yêu cầu đang chờ xác nhận.`;rideMenu.appendChild(b)}}).catch(()=>{});showWaiting();window.addEventListener('workspace:reload',showWaiting)}
  // V24: the same for the instalment applications that wait for a decision
  const installMenu=document.querySelector('.work-sidebar a[href="/manager/installments"]');
  if(installMenu){const showPending=()=>fetch('/api/v1/manager/installments/backlog',{credentials:'same-origin',headers:{Accept:'application/json'}}).then(r=>r.ok?r.json():null).then(c=>{installMenu.querySelector('.menu-badge')?.remove();const n=c?c.pending:0;if(n>0){const b=document.createElement('span');b.className='menu-badge';b.textContent=n>99?'99+':String(n);b.title=`${n} hồ sơ đang chờ duyệt.`;installMenu.appendChild(b)}}).catch(()=>{});showPending();window.addEventListener('workspace:reload',showPending)}
  if(page==='/admin/accounts'){const b=document.querySelector('#create-account');if(b)b.hidden=false}window.addEventListener('workspace:reload',()=>load());setupFilters();load();
})();
