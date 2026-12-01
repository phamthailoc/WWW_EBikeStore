(() => {
  const flow=document.body.dataset.mode||'',api=document.body.dataset.api||'',target=document.querySelector('#flow-extra'),notice=document.querySelector('#notice');
  const escape=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const get=async url=>{const r=await fetch(url,{credentials:'same-origin',headers:{Accept:'application/json'}});if(r.status===401){location.href='/login?returnTo='+encodeURIComponent(location.pathname);throw Error('Vui lòng đăng nhập để tiếp tục.')}if(!r.ok){const e=Error(await r.text());e.status=r.status;throw e}return r.status===204?null:r.json()};
  const post=async(url,data,method='POST')=>{const r=await fetch(url,{method,credentials:'same-origin',headers:{'Content-Type':'application/json',Accept:'application/json'},body:JSON.stringify(data)});if(r.status===401){location.href='/login';throw Error('Vui lòng đăng nhập để tiếp tục.')}if(!r.ok)throw Error(await r.text());return r.status===204?null:r.json()};
  const tell=(s,error=false)=>{notice.textContent=s;notice.hidden=false;notice.classList.toggle('error',error)};
  const finish=()=>{document.querySelector('#loading').hidden=true};
  // V22: colours the customer asked to be told about when they are back in stock, listed under the favourites.
  // The server's error body is JSON ({"detail":...} or {"message":...}); show its text, not the raw body.
  const apiMessage=err=>{try{const b=JSON.parse(err.message);return (b.detail||b.message||b.error||err.message)}catch{return (err.message)}};
  // A waiting row is "back" as soon as the colour has stock; a used row of a colour that sold out again must be re-requested on the bike page.
  const stockTag=r=>!r.onSale?['out','Đã ngừng bán']:r.stockQuantity>0?['ok','Đã có hàng lại']:r.notifiedAt?['out','Đã hết hàng lại']:['low','Đang chờ hàng'];
  // Still waiting: "Stop alert". Already told, or the colour is withdrawn: just "Remove" the row. Sold out again after the notice: also offer "Notify me again".
  const alertButtons=r=>{const waiting=r.onSale&&r.stockQuantity<1&&!r.notifiedAt;const again=r.onSale&&r.stockQuantity<1&&r.notifiedAt?`<button class="table-action" data-renew-alert="${r.variantId}">${'Báo lại'}</button> `:'';return again+`<button class="table-action" data-cancel-alert="${r.variantId}">${waiting?'Dừng báo hàng':'Xóa'}</button>`};
  const loadStockAlerts=async()=>{
    let box=document.querySelector('#stock-alerts');
    if(!box){box=document.createElement('section');box.id='stock-alerts';box.className='stock-alerts';target.after(box);
      // One request at a time: every button of the list is locked while one is being sent, so a double click cannot send twice.
      const lock=on=>box.querySelectorAll('button').forEach(x=>{x.disabled=on});
      box.addEventListener('click',async e=>{const renew=e.target.closest('[data-renew-alert]'),cancel=e.target.closest('[data-cancel-alert]'),b=renew||cancel;if(!b||b.disabled)return;lock(true);
        try{
          if(renew){const saved=await post('/api/v1/stock-alerts',{variantId:Number(renew.dataset.renewAlert)});tell(saved&&(saved.notifiedAt||saved.stockQuantity>0)?'Màu xe này đang còn hàng, bạn có thể đặt mua ngay.':'Đã đăng ký. Chúng tôi sẽ báo khi màu này có hàng lại.')}
          else{await post(`/api/v1/stock-alerts/${Number(cancel.dataset.cancelAlert)}`,{},'DELETE');tell('Đã hủy đăng ký báo hàng.')}
          loadStockAlerts()}
        catch(err){lock(false);tell(apiMessage(err),true)}})
      box.innerHTML=`<h2>${'Xe đang chờ có hàng'}</h2><p class="empty">${'Đang tải…'}</p>`}

    try{const rows=await get('/api/v1/stock-alerts');
      if(!rows||!rows.length){box.innerHTML=`<h2>${'Xe đang chờ có hàng'}</h2><p class="empty">${'Bạn chưa đăng ký báo xe nào. Khi một màu xe hết hàng, nút "Báo tôi khi có hàng" ở trang xe sẽ nhắn bạn khi có lại.'}</p>`;return}
      box.innerHTML=`<h2>${'Xe đang chờ có hàng'}</h2><ul class="stock-alert-list">${rows.map(r=>`<li data-variant-id="${r.variantId}">${r.onSale?`<a href="/product/${encodeURIComponent(r.productSlug)}">${escape(r.productName)} · ${escape(r.colorName)}</a>`:`<span class="stock-alert-name">${escape(r.productName)} · ${escape(r.colorName)}</span>`} <span class="stock-tag ${stockTag(r)[0]}">${stockTag(r)[1]}</span> ${alertButtons(r)}</li>`).join('')}</ul>`}
    catch(err){if(err.status===403){box.innerHTML=`<h2>${'Xe đang chờ có hàng'}</h2><p class="empty">${'Chỉ tài khoản khách hàng mới đăng ký báo hàng được. Hãy đăng nhập bằng tài khoản khách hàng.'}</p>`}else{box.innerHTML=`<h2>${'Xe đang chờ có hàng'}</h2><p class="empty">${'Không tải được danh sách báo hàng. Vui lòng thử lại sau.'}</p>`}}
  };
  const productCard=p=>`<article class="favorite-card"><a href="/product/${encodeURIComponent(p.slug)}"><img src="${escape(p.images?.[0]||'/images/hero-fallback.svg')}" alt="${escape(p.name)}"><p class="eyebrow">${escape(p.category?.name||'KINETIC')}</p><h2>${escape(p.name)}</h2><p class="favorite-price">${Number(p.discountPrice||p.price||0).toLocaleString('vi-VN')} ₫</p></a><div class="product-action"><a class="button compact ghost" href="/product/${encodeURIComponent(p.slug)}">${'Xem chi tiết'}</a><button class="table-action" data-remove-product="${p.id}">${'Bỏ yêu thích'}</button></div></article>`;
  const renderProducts=(products,emptyText)=>{finish();if(!products.length){target.innerHTML=`<p class="empty">${emptyText}</p>`;return}target.innerHTML=`<div class="favorite-grid">${products.map(productCard).join('')}</div>`};
  target?.addEventListener('click',async e=>{const b=e.target.closest('[data-remove-product]');if(!b)return;const id=Number(b.dataset.removeProduct);try{await post(`/api/v1/favorites/${id}`,{},'DELETE');location.reload()}catch(err){tell(err.message,true)}});
  const vnpayEnabled=document.body.dataset.vnpayEnabled==='true';
  const vnpayReasons={'07':'Giao dịch bị nghi ngờ gian lận.','09':'Thẻ hoặc tài khoản chưa đăng ký Internet Banking.','10':'Xác thực thông tin thẻ sai quá 3 lần.','11':'Đã hết thời gian chờ thanh toán.','12':'Thẻ hoặc tài khoản đang bị khóa.','13':'Nhập sai mã OTP.','24':'Bạn đã hủy giao dịch.','51':'Tài khoản không đủ số dư.','65':'Tài khoản đã vượt hạn mức giao dịch trong ngày.','75':'Ngân hàng đang bảo trì.','79':'Nhập sai mật khẩu thanh toán quá số lần quy định.'};
  const paymentRow=(name,value)=>value==null||value===''?'':`<p><span>${name}</span><strong>${escape(value)}</strong></p>`;
  const renderPaymentReturn=async()=>{
    document.body.classList.add('commerce-page');document.querySelector('#data-table')?.remove();
    const links='<div class="success-actions"><a class="button compact" href="/customer/orders">' + 'Đơn hàng của tôi <i class="ph ph-arrow-up-right" aria-hidden="true"></i>' + '</a><a href="/products">' + 'Tiếp tục mua sắm' + '</a></div>';
    if(!new URLSearchParams(location.search).has('vnp_TxnRef')){finish();target.innerHTML=`<div class="empty"><h2>${'Không có thông tin thanh toán'}</h2><p>${'Trang này chỉ hiển thị kết quả khi VNPay chuyển bạn về sau khi thanh toán.'}</p>${links}</div>`;return}
    const result=await get('/api/v1/payments/vnpay/return'+location.search);finish();
    if(result.success){try{const last=JSON.parse(localStorage.getItem('kinetic_last_order')||'null');if(last&&last.id===result.orderId)localStorage.setItem('kinetic_last_order',JSON.stringify({...last,paymentStatus:'PAID'}))}catch{}}
    const title=result.success?(result.paymentMethod==='INSTALLMENT'?'Đã nhận khoản trả trước':'Thanh toán thành công'):!result.valid?'Không xác minh được kết quả thanh toán':'Thanh toán chưa thành công';
    const message=result.success?(result.paymentMethod==='INSTALLMENT'?'Cảm ơn bạn. KINETIC đã nhận được khoản trả trước của đơn hàng; phần còn lại thanh toán theo hồ sơ trả góp.':'Cảm ơn bạn. KINETIC đã nhận được thanh toán cho đơn hàng.'):!result.valid?'Dữ liệu trả về từ VNPay không hợp lệ nên hệ thống không ghi nhận. Nếu tài khoản đã bị trừ tiền, vui lòng liên hệ cửa hàng.':(vnpayReasons[result.responseCode]||`${'VNPay trả về mã'} ${result.responseCode||'không xác định'}.`)+' ' + 'Đơn hàng vẫn được giữ, bạn có thể thanh toán lại.' + '';
    const amount=result.amount==null?null:KineticCart.money(result.amount);
    const retry=!result.success&&result.valid&&result.orderId&&vnpayEnabled?`<p><button type="button" class="button compact" id="retryVnPay" data-order-id="${escape(result.orderId)}">${'Thanh toán lại qua VNPay'}</button></p>`:'';
    target.innerHTML=`<section class="commerce-card order-success"><div class="success-check" aria-hidden="true">${result.success?'✓':'!'}</div><h2>${title}</h2><p>${escape(message)}</p>${result.orderNumber?`<strong class="order-number">${escape(result.orderNumber)}</strong>`:''}<div class="order-success-details">${paymentRow('Số tiền',amount)}${paymentRow('Mã giao dịch VNPay',result.transactionNo)}${paymentRow('Ngân hàng',result.bankCode)}${paymentRow('Trạng thái thanh toán',result.paymentStatus)}</div>${retry}${links}</section>`;
    document.querySelector('#retryVnPay')?.addEventListener('click',async e=>{const b=e.currentTarget;b.disabled=true;try{const payment=await post('/api/v1/payments/vnpay/create',{orderId:Number(b.dataset.orderId)});location.href=payment.paymentUrl}catch(err){b.disabled=false;tell(err.message,true)}});
  };
  const init=async()=>{
    if(['cart','checkout','checkout-success'].includes(flow)){await window.KineticCommerce.init(flow,target,finish,tell);return}
    // One id per browser tab: the server remembers the last bikes it suggested under this id, so a follow-up
    // such as "xe đầu tiên giá bao nhiêu?" refers to the right bike and different visitors never share a conversation.
    if(flow==='favorites'){try{const data=await get(api);renderProducts(data||[],'Bạn chưa lưu mẫu xe yêu thích nào. Hãy khám phá cửa hàng để chọn xe.')}catch(e){tell(e.message,true);finish()}loadStockAlerts();return}
    if(flow==='support'){try{const [rows,faq]=await Promise.all([get(api),get('/api/v1/faq').catch(()=>[])]);finish();window.KineticSupport.render(target,Array.isArray(rows)?rows:[],Array.isArray(faq)?faq:[])}catch(e){tell(e.message,true);finish()}return}
    if(flow==='warranty'){window.KineticWarranty.renderLookup(target,finish);return}
    if(flow==='payment-return'){await renderPaymentReturn();return}
    finish();
  };
  init().catch(e=>tell(e.message,true));
})();
