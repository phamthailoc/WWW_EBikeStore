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
  header.append(identity, close);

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
  composer.append(input, submit);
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

  const prompts = element('div', 'chat-prompts');
  if (messages.length) {
    messages.forEach(render);
  } else {
    render({role: 'answer', text: 'Chào bạn! Bạn đang tìm xe điện để đi học, đi làm hay dạo phố?'});
    for (const question of ['Xe dưới 20 triệu', 'Xe đi làm hằng ngày', 'Showroom ở đâu?']) {
      const button = element('button', '', question);
      button.type = 'button';
      button.addEventListener('click', () => {
        input.value = question;
        form.requestSubmit();
      });
      prompts.append(button);
    }
    log.append(prompts);
  }

  function setOpen(open) {
    panel.hidden = !open;
    launcher.hidden = open;
    launcher.setAttribute('aria-expanded', String(open));
    if (open) {
      close.focus({preventScroll: true});
      log.scrollTop = log.scrollHeight;
    } else launcher.focus();
  }
  launcher.addEventListener('click', () => setOpen(panel.hidden));
  close.addEventListener('click', () => setOpen(false));
  root.addEventListener('keydown', event => {
    if (event.key === 'Escape' && !panel.hidden) {
      event.preventDefault();
      setOpen(false);
    }
  });

  form.addEventListener('submit', async event => {
    event.preventDefault();
    const question = input.value.trim();
    if (!question || submit.disabled) return;
    prompts.remove();
    append({role: 'user', text: question});
    input.value = '';
    submit.disabled = true;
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
    } finally {
      clearTimeout(timeout);
      submit.disabled = false;
    }
  });

  if (new URLSearchParams(location.search).get('chat') === '1') setOpen(true);
})();
