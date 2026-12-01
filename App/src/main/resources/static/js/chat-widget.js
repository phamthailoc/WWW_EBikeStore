(() => {
  if (document.querySelector('#chat-widget')) return;

  const historyKey = 'kinetic_chat_messages';
  const element = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text) node.textContent = text;
    return node;
  };
  const root = element('div', 'chat-widget');
  root.id = 'chat-widget';
  function icon(name) {
    const node = element('i', 'ph ph-' + name);
    node.setAttribute('aria-hidden', 'true');
    return node;
  }

  function robotMark() {
    const mark = element('span', 'chat-brand-mark');
    mark.setAttribute('aria-hidden', 'true');
    const face = element('span', 'chat-robot-face');
    face.append(element('span', 'chat-robot-smile'));
    mark.append(element('span', 'chat-robot-antenna'), face);
    return mark;
  }

  const launcher = element('button', 'chat-launcher');
  launcher.append(robotMark());
  launcher.type = 'button';
  launcher.setAttribute('aria-label', 'Mở chatbot tư vấn xe');
  launcher.setAttribute('aria-expanded', 'false');
  launcher.setAttribute('aria-controls', 'chat-panel');

  const panel = element('section', 'chat-panel');
  panel.id = 'chat-panel';
  panel.hidden = true;
  panel.setAttribute('role', 'dialog');
  panel.setAttribute('aria-labelledby', 'chat-title');
  const header = element('div', 'chat-panel-header');
  const identity = element('div', 'chat-identity');
  const heading = element('h2', '', 'Trợ lý AI KINETIC');
  heading.id = 'chat-title';
  const close = element('button', 'chat-close');
  close.append(icon('x'));
  close.type = 'button';
  close.setAttribute('aria-label', 'Đóng chatbot');
  identity.append(robotMark(), heading);
  const headerActions = element('div', 'chat-header-actions');
  headerActions.append(close);
  header.append(identity, headerActions);

  const log = element('div', 'chat-widget-log');
  log.id = 'chatlog';
  log.setAttribute('role', 'log');
  log.setAttribute('aria-live', 'polite');
  log.setAttribute('aria-relevant', 'additions');
  const form = element('form', 'chat-widget-form');
  form.id = 'chatForm';
  const label = element('label', '', 'Câu hỏi của bạn');
  label.htmlFor = 'chat-question';
  const input = element('textarea');
  input.id = 'chat-question';
  input.name = 'message';
  input.rows = 2;
  input.maxLength = 1000;
  input.required = true;
  input.placeholder = 'Nhập câu hỏi về xe…';
  const submit = element('button', 'chat-send');
  submit.append(icon('arrow-up'));
  submit.setAttribute('aria-label', 'Gửi câu hỏi');
  submit.type = 'submit';
  const status = element('p', 'chat-widget-status');
  status.setAttribute('role', 'status');
  const composer = element('div', 'chat-composer');
  const promptToggle = element('button', 'chat-suggestion-toggle');
  promptToggle.type = 'button';
  promptToggle.append(icon('list-bullets'));
  promptToggle.title = 'Gợi ý câu hỏi';
  promptToggle.setAttribute('aria-label', 'Gợi ý câu hỏi');
  promptToggle.setAttribute('aria-expanded', 'false');
  promptToggle.setAttribute('aria-controls', 'chat-suggestions');
  headerActions.prepend(promptToggle);
  composer.append(input, submit);
  function resizeInput() {
    if (panel.hidden) return;
    const limit = Math.max(56, Math.min(160, Math.floor(innerHeight * .25)));
    input.style.height = 'auto';
    input.style.maxHeight = `${limit}px`;
    input.style.height = `${Math.max(56, Math.min(input.scrollHeight, limit))}px`;
    input.style.overflowY = input.scrollHeight > limit ? 'auto' : 'hidden';
  }
  input.addEventListener('input', resizeInput);
  window.addEventListener('resize', resizeInput);
  form.append(label, composer, status);
  panel.append(header, log, form);
  root.append(panel, launcher);
  document.body.append(root);

  let chatId;
  let messages = [];
  try {
    chatId = sessionStorage.getItem('kinetic_chat_id');
    const saved = JSON.parse(sessionStorage.getItem(historyKey) || '[]');
    if (Array.isArray(saved)) messages = saved.filter(m => m && typeof m.text === 'string' && ['user', 'answer'].includes(m.role)).slice(-20);
  } catch { /* Chat remains usable when browser storage is unavailable. */ }
  if (!chatId) chatId = globalThis.crypto?.randomUUID?.() ?? `chat-${Date.now()}-${Math.random().toString(36).slice(2)}`;
  try { sessionStorage.setItem('kinetic_chat_id', chatId); } catch { /* Keep this page's chat id. */ }

  function render(message) {
    const bubble = element('div', 'chat-message chat-' + message.role);
    bubble.append(element('p', '', message.text));
    if (message.role === 'answer' && Array.isArray(message.recommendations)) {
      const cards = element('ul', 'chat-cards');
      message.recommendations.slice(0, 5).forEach(product => {
        if (!product || typeof product.slug !== 'string') return;
        const item = element('li');
        const link = element('a', 'chat-product-link');
        link.href = '/product/' + encodeURIComponent(product.slug);
        const details = element('span', 'chat-product-details');
        details.append(element('strong', '', product.name || product.slug));
        if (product.price != null && Number.isFinite(Number(product.price))) {
          details.append(element('span', 'chat-product-price', new Intl.NumberFormat('vi-VN').format(Number(product.price)) + ' ₫'));
        }
        link.append(details, icon('arrow-up-right'));
        item.append(link);
        cards.append(item);
      });
      if (cards.children.length) bubble.append(cards);
    }
    log.append(bubble);
    log.scrollTop = log.scrollHeight;
  }

  function append(message) {
    messages.push(message);
    messages = messages.slice(-20);
    render(message);
    try { sessionStorage.setItem(historyKey, JSON.stringify(messages)); } catch { /* Keep the current conversation on screen. */ }
  }

  const prompts = element('section', 'chat-suggestions');
  prompts.id = 'chat-suggestions';
  prompts.hidden = true;
  prompts.setAttribute('aria-labelledby', 'chat-suggestions-title');
  const promptsHeading = element('div', 'chat-suggestions-heading');
  const promptsTitle = element('h3', '', 'Gợi ý câu hỏi');
  promptsTitle.id = 'chat-suggestions-title';
  const promptsClose = element('button', 'chat-suggestions-close');
  promptsClose.type = 'button';
  promptsClose.append(icon('x'));
  promptsClose.setAttribute('aria-label', 'Đóng gợi ý');
  promptsHeading.append(promptsTitle, promptsClose);
  const promptList = element('div', 'chat-suggestions-list');
  const groups = [
    ['5 câu hỏi thường gặp', [
      ['Xe dưới 20 triệu', 'Cửa hàng có những mẫu xe điện nào dưới 20 triệu?'],
      ['Quãng đường mỗi lần sạc', 'Có mẫu xe nào đi được trên 60 km mỗi lần sạc?'],
      ['Mua xe trả góp', 'Mua xe trả góp cần những điều kiện và giấy tờ gì?'],
      ['Thanh toán VNPay', 'Tôi thanh toán đơn mua xe qua VNPay như thế nào?'],
      ['Bảo hành xe', 'Xe được bảo hành bao lâu và bảo hành những bộ phận nào?']
    ]],
    ['Theo nhu cầu mua xe', [
      ['Đi làm hằng ngày', 'Tôi có khoảng 20 triệu, cần xe đi làm 20 km mỗi ngày. Tôi ưu tiên xe bền, dễ sử dụng. Có mẫu nào phù hợp?'],
      ['Sinh viên đi học', 'Tôi là sinh viên, ngân sách 15–18 triệu, đi học khoảng 10 km mỗi ngày và cần xe nhỏ gọn. Nên chọn mẫu nào?'],
      ['Thường chở thêm người', 'Tôi có khoảng 25 triệu, thường chở thêm một người và đi khoảng 30 km mỗi ngày. Cửa hàng có xe nào phù hợp?'],
      ['Đi chợ, di chuyển gần', 'Tôi cần xe đi chợ khoảng 10 km mỗi ngày, yên thấp và có chỗ để đồ. Ngân sách dưới 20 triệu, nên chọn mẫu nào?']
    ]]
  ];
  for (const [title, questions] of groups) {
    const group = element('section', 'chat-suggestion-group');
    group.append(element('h4', '', title));
    for (const [name, question] of questions) {
      const button = element('button', 'chat-prompt-question');
      button.type = 'button';
      button.append(element('strong', '', name), element('span', '', question));
      button.addEventListener('click', () => {
        input.value = question;
        setPromptsOpen(false);
        input.focus({preventScroll: true});
        input.setSelectionRange(input.value.length, input.value.length);
        input.dispatchEvent(new Event('input', {bubbles: true}));
      });
      group.append(button);
    }
    promptList.append(group);
  }
  prompts.append(promptsHeading, element('p', 'chat-suggestions-help', 'Chọn câu để điền vào ô chat. Bạn có thể sửa trước khi gửi.'), promptList);
  header.append(prompts);
  function setPromptsOpen(open, returnFocus = false) {
    prompts.hidden = !open;
    promptToggle.setAttribute('aria-expanded', String(open));
    if (open) {
      promptList.scrollTop = 0;
      promptList.querySelector('button')?.focus({preventScroll: true});
    } else if (returnFocus) promptToggle.focus({preventScroll: true});
  }
  promptToggle.addEventListener('click', () => setPromptsOpen(prompts.hidden));
  promptsClose.addEventListener('click', () => setPromptsOpen(false, true));
  document.addEventListener('pointerdown', event => {
    if (!prompts.hidden && !prompts.contains(event.target) && !promptToggle.contains(event.target)) setPromptsOpen(false);
  });
  const reducedMotion = matchMedia('(prefers-reduced-motion: reduce)');
  function refreshIconMotion() {
    root.classList.toggle('is-motion-paused', reducedMotion.matches);
    root.classList.toggle('is-page-hidden', document.hidden);
  }
  reducedMotion.addEventListener('change', refreshIconMotion);
  document.addEventListener('visibilitychange', refreshIconMotion);
  refreshIconMotion();
  if (messages.length) {
    messages.forEach(render);
  } else {
    render({role: 'answer', text: 'Chào bạn! Bạn đang tìm xe điện để đi học, đi làm hay dạo phố?'});
  }

  function setOpen(open) {
    panel.hidden = !open;
    launcher.hidden = open;
    launcher.setAttribute('aria-expanded', String(open));
    if (open) {
      resizeInput();
      close.focus({preventScroll: true});
      log.scrollTop = log.scrollHeight;
    } else launcher.focus();
    if (!open) setPromptsOpen(false);
  }
  launcher.addEventListener('click', () => setOpen(panel.hidden));
  close.addEventListener('click', () => setOpen(false));
  root.addEventListener('keydown', event => {
    if (event.key === 'Escape' && !panel.hidden) {
      event.preventDefault();
      if (!prompts.hidden) setPromptsOpen(false, true);
      else setOpen(false);
    }
  });

  form.addEventListener('submit', async event => {
    event.preventDefault();
    const question = input.value.trim();
    if (!question || submit.disabled) return;
    append({role: 'user', text: question});
    input.value = '';
    resizeInput();
    submit.disabled = true;
    root.classList.add('is-thinking');
    setPromptsOpen(false);
    promptToggle.disabled = true;
    status.textContent = 'Đang tìm thông tin…';
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), 45000);
    try {
      const response = await fetch('/api/v1/chatbot/ask', {
        method: 'POST', credentials: 'same-origin', signal: controller.signal,
        headers: {'Content-Type': 'application/json', Accept: 'application/json'},
        body: JSON.stringify({message: question, chatId})
      });
      const data = await response.json();
      if (!response.ok) throw Error(data.message || data.detail || 'Chưa gửi được câu hỏi. Vui lòng thử lại.');
      append({role: 'answer', text: data.answer || 'Chưa tìm thấy thông tin phù hợp.', recommendations: data.recommendations});
      status.textContent = '';
    } catch (error) {
      status.textContent = error.name === 'AbortError' ? 'Phản hồi mất nhiều thời gian. Bạn vui lòng thử lại.' : error.message;
      if (!input.value) input.value = question;
      resizeInput();
    } finally {
      clearTimeout(timeout);
      submit.disabled = false;
      root.classList.remove('is-thinking');
      promptToggle.disabled = false;
    }
  });

  if (new URLSearchParams(location.search).get('chat') === '1') setOpen(true);
})();
