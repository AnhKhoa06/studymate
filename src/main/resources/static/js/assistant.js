(function () {
  "use strict";

  var STORAGE_PREFIX = "studymate-assistant-chat-v1:";
  var HISTORY_TTL_MS = 2 * 60 * 60 * 1000; // Tự xóa sau 2 giờ không hoạt động
  var MAX_STORED_MESSAGES = 30;

  function formatTime(date) {
    var hh = String(date.getHours()).padStart(2, "0");
    var mm = String(date.getMinutes()).padStart(2, "0");
    return hh + ":" + mm;
  }

  function isSafeInternalUrl(url) {
    return typeof url === "string" && url.startsWith("/") && !url.startsWith("//");
  }

  function createEl(tag, className, text) {
    var el = document.createElement(tag);
    if (className) el.className = className;
    if (text !== undefined && text !== null) el.textContent = text;
    return el;
  }

  function appendFormattedInline(parent, text) {
    var tokenRegex = /(`[^`\n]+`|\*\*[^*\n]+?\*\*|\*[^*\n]+?\*)/g;
    var lastIndex = 0;
    var match;

    while ((match = tokenRegex.exec(text)) !== null) {
      if (match.index > lastIndex) {
        parent.appendChild(document.createTextNode(text.slice(lastIndex, match.index)));
      }
      var token = match[0];
      if (token.startsWith("`") && token.endsWith("`")) {
        parent.appendChild(createEl("code", "assistant-md__code", token.slice(1, -1)));
      } else if (token.startsWith("**") && token.endsWith("**")) {
        parent.appendChild(createEl("strong", "assistant-md__strong", token.slice(2, -2)));
      } else if (token.startsWith("*") && token.endsWith("*")) {
        parent.appendChild(createEl("em", "assistant-md__em", token.slice(1, -1)));
      } else {
        parent.appendChild(document.createTextNode(token));
      }
      lastIndex = tokenRegex.lastIndex;
    }

    if (lastIndex < text.length) {
      parent.appendChild(document.createTextNode(text.slice(lastIndex)));
    }
  }

  function renderMarkdownSafe(text) {
    var container = createEl("div", "assistant-md");
    var raw = String(text || "").replace(/\r\n/g, "\n");
    var lines = raw.split("\n");
    var currentList = null;
    var currentListType = null;

    function closeList() {
      currentList = null;
      currentListType = null;
    }

    lines.forEach(function (line) {
      var trimmed = line.trim();
      if (!trimmed) {
        closeList();
        return;
      }

      if (/^([-*_]){3,}$/.test(trimmed)) {
        closeList();
        container.appendChild(createEl("hr", "assistant-md__hr"));
        return;
      }

      var headingMatch = trimmed.match(/^#{1,4}\s+(.+)$/);
      if (headingMatch) {
        closeList();
        var heading = createEl("h4", "assistant-md__heading");
        appendFormattedInline(heading, headingMatch[1].trim());
        container.appendChild(heading);
        return;
      }

      var ulMatch = line.match(/^(\s*)[-*•]\s+(.+)$/);
      if (ulMatch) {
        if (currentListType !== "ul") {
          currentList = createEl("ul", "assistant-md__list");
          currentListType = "ul";
          container.appendChild(currentList);
        }
        var isNested = ulMatch[1].length >= 2;
        var li = createEl("li", isNested ? "assistant-md__li assistant-md__li--nested" : "assistant-md__li");
        appendFormattedInline(li, ulMatch[2].trim());
        currentList.appendChild(li);
        return;
      }

      var olMatch = line.match(/^(\s*)\d+[.)]\s+(.+)$/);
      if (olMatch) {
        if (currentListType !== "ol") {
          currentList = createEl("ol", "assistant-md__list assistant-md__list--ordered");
          currentListType = "ol";
          container.appendChild(currentList);
        }
        var isNestedOl = olMatch[1].length >= 2;
        var oli = createEl("li", isNestedOl ? "assistant-md__li assistant-md__li--nested" : "assistant-md__li");
        appendFormattedInline(oli, olMatch[2].trim());
        currentList.appendChild(oli);
        return;
      }

      closeList();
      var p = createEl("p", "assistant-md__p");
      appendFormattedInline(p, trimmed);
      container.appendChild(p);
    });

    return container;
  }

  function clearAllAssistantHistory() {
    try {
      var keysToRemove = [];
      for (var i = 0; i < localStorage.length; i++) {
        var key = localStorage.key(i);
        if (key && key.indexOf(STORAGE_PREFIX) === 0) {
          keysToRemove.push(key);
        }
      }
      keysToRemove.forEach(function (k) {
        localStorage.removeItem(k);
      });
    } catch (e) {}
  }

  function initAssistantRoot(root) {
    var chatStream = root.querySelector("#assistantChatStream");
    var form = root.querySelector("#assistantComposerForm");
    var promptInput = root.querySelector("#assistantPromptInput");
    var sendBtn = root.querySelector("#assistantSendBtn");
    var groupRow = root.querySelector("#assistantGroupRow");
    var groupInput = root.querySelector("#groupNameInput");
    var resetBtn = root.querySelector("#assistantResetBtn");

    if (!chatStream || !form || !promptInput || !sendBtn) return;

    var userInitial = root.getAttribute("data-user-initial") || "B";
    var userKey = (root.getAttribute("data-user-key") || "default").trim().toLowerCase();
    var storageKey = STORAGE_PREFIX + userKey;
    var modeButtons = root.querySelectorAll(".assistant-mode-btn");
    var presetButtons = root.querySelectorAll(".assistant-chip");
    var currentMode = "ask";
    var isSending = false;
    var historyItems = [];

    // Giữ lại lời chào mặc định ban đầu để khôi phục khi bấm Làm mới
    var initialGreetingNode = chatStream.firstElementChild ? chatStream.firstElementChild.cloneNode(true) : null;

    var toggleBtn = document.getElementById("assistantToggleBtn");
    var closeBtn = root.querySelector("#assistantCloseBtn");
    var isPopup = root.id === "assistantWidget";

    function scrollToBottom() {
      chatStream.scrollTop = chatStream.scrollHeight;
    }

    function loadHistoryFromStorage() {
      try {
        var raw = localStorage.getItem(storageKey);
        if (!raw) return [];
        var parsed = JSON.parse(raw);
        if (!parsed || typeof parsed.updatedAt !== "number" || !Array.isArray(parsed.messages)) {
          localStorage.removeItem(storageKey);
          return [];
        }
        if (Date.now() - parsed.updatedAt > HISTORY_TTL_MS) {
          localStorage.removeItem(storageKey);
          return [];
        }
        return parsed.messages.slice(-MAX_STORED_MESSAGES);
      } catch (e) {
        return [];
      }
    }

    function saveHistoryToStorage() {
      try {
        var trimmed = historyItems.slice(-MAX_STORED_MESSAGES);
        historyItems = trimmed;
        if (trimmed.length === 0) {
          localStorage.removeItem(storageKey);
          return;
        }
        localStorage.setItem(
          storageKey,
          JSON.stringify({
            updatedAt: Date.now(),
            messages: trimmed,
          })
        );
      } catch (e) {}
    }

    function syncSendButton() {
      var hasContent = promptInput.value.trim().length > 0;
      sendBtn.disabled = isSending || !hasContent;
      sendBtn.title = hasContent ? "Gửi tin nhắn" : "Nhập nội dung để gửi";
    }

    function autoResizeTextarea() {
      promptInput.style.height = "auto";
      var nextHeight = Math.min(Math.max(promptInput.scrollHeight, 40), 112);
      promptInput.style.height = nextHeight + "px";
      promptInput.style.overflowY = promptInput.scrollHeight > 112 ? "auto" : "hidden";
    }

    function setMode(mode) {
      currentMode = mode === "checklist" ? "checklist" : "ask";
      modeButtons.forEach(function (b) {
        var active = b.getAttribute("data-mode") === currentMode;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-selected", active ? "true" : "false");
      });

      if (currentMode === "checklist") {
        promptInput.setAttribute("name", "chatContent");
        promptInput.setAttribute("placeholder", "Dán nội dung trao đổi của nhóm (mỗi dòng 1 ý)...");
        if (groupRow) groupRow.removeAttribute("hidden");
        if (groupInput) groupInput.disabled = false;
      } else {
        promptInput.setAttribute("name", "question");
        promptInput.setAttribute("placeholder", "Hỏi tìm phòng trống, lịch tuần, tìm bạn học hoặc kế hoạch ôn thi... (Enter gửi)");
        if (groupRow) groupRow.setAttribute("hidden", "");
        if (groupInput) groupInput.disabled = true;
      }
      autoResizeTextarea();
    }

    if (isPopup && toggleBtn) {
      function openWidget() {
        root.removeAttribute("hidden");
        toggleBtn.setAttribute("aria-expanded", "true");
        autoResizeTextarea();
        scrollToBottom();
        promptInput.focus();
      }
      function closeWidget() {
        root.setAttribute("hidden", "");
        toggleBtn.setAttribute("aria-expanded", "false");
      }
      toggleBtn.addEventListener("click", function () {
        if (root.hasAttribute("hidden")) openWidget();
        else closeWidget();
      });
      if (closeBtn) closeBtn.addEventListener("click", closeWidget);
      root.addEventListener("keydown", function (e) {
        if (e.key === "Escape") {
          closeWidget();
          toggleBtn.focus();
        }
      });
    }

    function getCsrfToken() {
      var csrfInput = form.querySelector('input[name="_csrf"]');
      return csrfInput && csrfInput.value ? csrfInput.value : "";
    }

    function renderUserMessage(text, modeLabel, timeStr) {
      var row = createEl("div", "assistant-msg assistant-msg--user");
      var bubble = createEl("div", "assistant-msg__bubble assistant-msg__bubble--user");
      var pre = createEl("pre", "assistant-msg__text", text);
      var meta = createEl(
        "div",
        "assistant-msg__meta assistant-msg__meta--user",
        modeLabel + " · " + (timeStr || formatTime(new Date()))
      );

      bubble.appendChild(pre);
      bubble.appendChild(meta);

      var avatar = createEl("span", "assistant-msg__avatar assistant-msg__avatar--user", userInitial);
      avatar.setAttribute("aria-label", "Bạn");

      row.appendChild(bubble);
      row.appendChild(avatar);
      chatStream.appendChild(row);
      scrollToBottom();
    }

    function appendAiBubbleShell(loading) {
      var row = createEl("div", "assistant-msg assistant-msg--ai");
      var avatar = createEl("span", "assistant-msg__avatar assistant-msg__avatar--ai");
      avatar.setAttribute("aria-label", "Trợ lý AI");
      avatar.innerHTML = '<svg class="icon icon--sm" aria-hidden="true"><use href="#icon-sparkles"/></svg>';

      var bubble = createEl(
        "div",
        loading ? "assistant-msg__bubble assistant-msg__bubble--ai assistant-msg__bubble--loading" : "assistant-msg__bubble assistant-msg__bubble--ai"
      );
      if (loading) {
        bubble.innerHTML = '<div class="assistant-typing" aria-label="AI đang xử lý"><span></span><span></span><span></span></div>';
      }

      row.appendChild(avatar);
      row.appendChild(bubble);
      chatStream.appendChild(row);
      scrollToBottom();
      return bubble;
    }

    function renderActionButton(action) {
      if (!action || !action.label || !isSafeInternalUrl(action.url)) return null;
      var a = createEl(
        "a",
        action.style === "primary" ? "btn btn--primary btn--sm assistant-action-btn" : "btn btn--secondary btn--sm assistant-action-btn",
        action.label
      );
      a.setAttribute("href", action.url);
      return a;
    }

    function renderCards(cards) {
      if (!Array.isArray(cards) || cards.length === 0) return null;
      var wrap = createEl("div", "assistant-cards");
      cards.forEach(function (card) {
        var item = createEl("div", "assistant-card");
        var head = createEl("div", "assistant-card__head");
        head.appendChild(createEl("strong", "assistant-card__title", card.title || ""));
        if (card.badge) {
          head.appendChild(createEl("span", "badge badge--sm badge--primary", card.badge));
        }
        item.appendChild(head);

        if (card.subtitle) {
          item.appendChild(createEl("p", "assistant-card__sub", card.subtitle));
        }
        if (card.meta) {
          item.appendChild(createEl("p", "assistant-card__meta", card.meta));
        }
        var btn = renderActionButton(card.action);
        if (btn) {
          var footer = createEl("div", "assistant-card__actions");
          footer.appendChild(btn);
          item.appendChild(footer);
        }
        wrap.appendChild(item);
      });
      return wrap;
    }

    function renderEditableChecklist(items, groupName, historyEntry) {
      if (!Array.isArray(items) || items.length === 0) return null;
      var box = createEl("div", "assistant-checklist-editor");
      var header = createEl("div", "assistant-checklist-editor__head");
      header.appendChild(createEl("span", "assistant-checklist-editor__title", "Chỉnh sửa checklist (nếu AI tóm tắt chưa sát ý):"));
      box.appendChild(header);

      var list = createEl("div", "assistant-checklist-editor__list");

      function persistChecklistEdits() {
        if (!historyEntry || !historyEntry.data) return;
        var updated = [];
        list.querySelectorAll(".assistant-checklist-row__input").forEach(function (inp) {
          var val = inp.value.trim();
          if (val) updated.push(val);
        });
        historyEntry.data.checklistItems = updated;
        saveHistoryToStorage();
      }

      function addRow(text) {
        var row = createEl("div", "assistant-checklist-row");
        var check = document.createElement("input");
        check.type = "checkbox";
        check.className = "assistant-checklist-row__check";
        check.setAttribute("aria-label", "Đánh dấu hoàn thành");

        var input = document.createElement("input");
        input.type = "text";
        input.className = "form-field__input assistant-checklist-row__input";
        input.value = text || "";
        input.placeholder = "Nội dung công việc...";
        input.addEventListener("input", persistChecklistEdits);

        var removeBtn = createEl("button", "assistant-checklist-row__remove", "×");
        removeBtn.type = "button";
        removeBtn.title = "Xóa mục này";
        removeBtn.setAttribute("aria-label", "Xóa mục này");
        removeBtn.addEventListener("click", function () {
          row.remove();
          persistChecklistEdits();
        });

        check.addEventListener("change", function () {
          input.classList.toggle("is-done", check.checked);
        });

        row.appendChild(check);
        row.appendChild(input);
        row.appendChild(removeBtn);
        list.appendChild(row);
      }

      items.forEach(addRow);
      box.appendChild(list);

      var toolbar = createEl("div", "assistant-checklist-editor__toolbar");
      var addBtn = createEl("button", "btn btn--secondary btn--sm", "+ Thêm mục");
      addBtn.type = "button";
      addBtn.addEventListener("click", function () {
        addRow("");
        var inputs = list.querySelectorAll(".assistant-checklist-row__input");
        if (inputs.length) inputs[inputs.length - 1].focus();
      });

      var copyBtn = createEl("button", "btn btn--primary btn--sm", "Sao chép checklist");
      copyBtn.type = "button";
      copyBtn.addEventListener("click", function () {
        var lines = [];
        list.querySelectorAll(".assistant-checklist-row").forEach(function (r) {
          var cb = r.querySelector(".assistant-checklist-row__check");
          var inp = r.querySelector(".assistant-checklist-row__input");
          var val = inp ? inp.value.trim() : "";
          if (val) {
            lines.push((cb && cb.checked ? "- [x] " : "- [ ] ") + val);
          }
        });
        if (!lines.length) return;
        var output = (groupName ? "Checklist " + groupName + ":\n" : "") + lines.join("\n");
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(output).then(function () {
            copyBtn.textContent = "Đã sao chép!";
            setTimeout(function () {
              copyBtn.textContent = "Sao chép checklist";
            }, 1800);
          });
        }
      });

      toolbar.appendChild(addBtn);
      toolbar.appendChild(copyBtn);
      box.appendChild(toolbar);
      return box;
    }

    function renderRoomRefineForm(params) {
      var refineUrl = form.getAttribute("data-refine-rooms-api");
      if (!refineUrl || !params || !params.date) return null;

      var wrap = createEl("form", "assistant-refine");
      wrap.appendChild(createEl("div", "assistant-refine__title", "Tiêu chí AI vừa hiểu (chỉnh trực tiếp nếu chưa đúng ý):"));

      var grid = createEl("div", "assistant-refine__grid");

      function addField(labelText, name, type, value, placeholder) {
        var f = createEl("label", "assistant-refine__field");
        f.appendChild(createEl("span", "assistant-refine__label", labelText));
        var inp = document.createElement("input");
        inp.type = type;
        inp.name = name;
        inp.className = "form-field__input assistant-refine__input";
        if (value !== undefined && value !== null) inp.value = String(value);
        if (placeholder) inp.placeholder = placeholder;
        if (type === "number") inp.min = "1";
        f.appendChild(inp);
        grid.appendChild(f);
        return inp;
      }

      var dateInp = addField("Ngày", "date", "date", params.date);
      var startInp = addField("Từ", "startTime", "time", params.startTime || "14:00");
      var endInp = addField("Đến", "endTime", "time", params.endTime || "16:00");
      var capInp = addField("Sức chứa", "minCapacity", "number", params.minCapacity || "", "VD: 6");
      var equipInp = addField("Thiết bị", "equipment", "text", params.equipment || "", "Máy chiếu...");
      var buildInp = addField("Tòa", "building", "text", params.building || "", "VD: A1");

      wrap.appendChild(grid);

      var actionsRow = createEl("div", "assistant-refine__actions");
      var submitBtn = createEl("button", "btn btn--primary btn--sm", "Tìm lại theo tiêu chí đã sửa");
      submitBtn.type = "submit";
      actionsRow.appendChild(submitBtn);
      wrap.appendChild(actionsRow);

      wrap.addEventListener("submit", function (e) {
        e.preventDefault();
        if (isSending) return;
        var summary = "Chỉnh bộ lọc phòng: " + dateInp.value + " (" + startInp.value + "–" + endInp.value + ")"
          + (capInp.value ? ", ≥" + capInp.value + " chỗ" : "")
          + (equipInp.value.trim() ? ", " + equipInp.value.trim() : "")
          + (buildInp.value.trim() ? ", tòa " + buildInp.value.trim() : "");

        var bodyParams = new URLSearchParams();
        bodyParams.append("date", dateInp.value);
        bodyParams.append("startTime", startInp.value);
        bodyParams.append("endTime", endInp.value);
        if (capInp.value) bodyParams.append("minCapacity", capInp.value);
        bodyParams.append("equipment", equipInp.value.trim());
        bodyParams.append("building", buildInp.value.trim());

        sendCustomRequest(refineUrl, bodyParams, summary, "Điều chỉnh tìm phòng");
      });

      return wrap;
    }

    function renderPartnerRefineForm(params) {
      var refineUrl = form.getAttribute("data-refine-partners-api");
      if (!refineUrl || !params) return null;

      var wrap = createEl("form", "assistant-refine");
      wrap.appendChild(createEl("div", "assistant-refine__title", "Tiêu chí tìm bạn học (chỉnh trực tiếp nếu cần):"));

      var grid = createEl("div", "assistant-refine__grid assistant-refine__grid--two");
      function addField(labelText, name, value, placeholder) {
        var f = createEl("label", "assistant-refine__field");
        f.appendChild(createEl("span", "assistant-refine__label", labelText));
        var inp = document.createElement("input");
        inp.type = "text";
        inp.name = name;
        inp.className = "form-field__input assistant-refine__input";
        inp.value = value || "";
        inp.placeholder = placeholder;
        f.appendChild(inp);
        grid.appendChild(f);
        return inp;
      }

      var facInp = addField("Khoa", "faculty", params.faculty, "VD: Công nghệ thông tin");
      var subInp = addField("Môn học", "subject", params.subject, "VD: OOP, CSDL...");
      wrap.appendChild(grid);

      var actionsRow = createEl("div", "assistant-refine__actions");
      var submitBtn = createEl("button", "btn btn--primary btn--sm", "Tìm lại bạn học");
      submitBtn.type = "submit";
      actionsRow.appendChild(submitBtn);
      wrap.appendChild(actionsRow);

      wrap.addEventListener("submit", function (e) {
        e.preventDefault();
        if (isSending) return;
        var summary = "Chỉnh bộ lọc tìm bạn: "
          + (facInp.value.trim() ? "Khoa " + facInp.value.trim() : "Mọi khoa")
          + (subInp.value.trim() ? " · Môn " + subInp.value.trim() : "");

        var bodyParams = new URLSearchParams();
        bodyParams.append("faculty", facInp.value.trim());
        bodyParams.append("subject", subInp.value.trim());
        sendCustomRequest(refineUrl, bodyParams, summary, "Điều chỉnh tìm bạn");
      });

      return wrap;
    }

    function renderAiResult(bubble, data, timeStr, historyEntry) {
      bubble.classList.remove("assistant-msg__bubble--loading");
      bubble.innerHTML = "";

      if (data.outcome === "OUT_OF_SCOPE") {
        bubble.classList.add("assistant-msg__bubble--guard");
      } else if (data.outcome === "NO_DATA") {
        bubble.classList.add("assistant-msg__bubble--nodata");
      }

      var contentEl = renderMarkdownSafe(data.answer || "Không có phản hồi.");
      bubble.appendChild(contentEl);

      if (data.notice) {
        bubble.appendChild(createEl("div", "assistant-notice", data.notice));
      }

      var cardsEl = renderCards(data.cards);
      if (cardsEl) bubble.appendChild(cardsEl);

      if (Array.isArray(data.checklistItems) && data.checklistItems.length > 0) {
        var groupName = data.extractedParams && data.extractedParams.groupName ? data.extractedParams.groupName : "";
        var editor = renderEditableChecklist(data.checklistItems, groupName, historyEntry);
        if (editor) bubble.appendChild(editor);
      }

      if (data.intent === "ROOM_SEARCH" && data.extractedParams) {
        var roomRefine = renderRoomRefineForm(data.extractedParams);
        if (roomRefine) bubble.appendChild(roomRefine);
      } else if (data.intent === "PARTNER_FIND" && data.extractedParams) {
        var partnerRefine = renderPartnerRefineForm(data.extractedParams);
        if (partnerRefine) bubble.appendChild(partnerRefine);
      }

      if (Array.isArray(data.actions) && data.actions.length > 0) {
        var actionBar = createEl("div", "assistant-action-bar");
        data.actions.forEach(function (act) {
          var btn = renderActionButton(act);
          if (btn) actionBar.appendChild(btn);
        });
        if (actionBar.childNodes.length > 0) bubble.appendChild(actionBar);
      }

      if (Array.isArray(data.suggestions) && data.suggestions.length > 0) {
        var chipBar = createEl("div", "assistant-inline-chips");
        data.suggestions.forEach(function (sug) {
          var chip = createEl("button", "assistant-inline-chip", sug);
          chip.type = "button";
          chip.addEventListener("click", function () {
            sendPrompt("ask", sug, "");
          });
          chipBar.appendChild(chip);
        });
        bubble.appendChild(chipBar);
      }

      var meta = createEl("div", "assistant-msg__meta");
      var badgeClass = "badge badge--sm ";
      var badgeLabel = data.intentLabel || "Trợ lý StudyMate";
      if (data.outcome === "OUT_OF_SCOPE") {
        badgeClass += "badge--accent";
        badgeLabel = "Ngoài phạm vi";
      } else if (data.outcome === "NO_DATA") {
        badgeClass += "badge--accent";
        badgeLabel = (data.intentLabel ? data.intentLabel + " · " : "") + "Không có dữ liệu";
      } else if (data.fallbackUsed) {
        badgeClass += "badge--accent";
        badgeLabel = "Chế độ dự phòng";
      } else if (data.intent === "OUT_OF_SCOPE") {
        badgeClass += "badge--primary";
        badgeLabel = data.intentLabel || "Trợ lý StudyMate";
      } else {
        badgeClass += "badge--primary";
        badgeLabel = (data.intentLabel ? data.intentLabel + " · " : "") + "Gemini AI";
      }

      meta.appendChild(createEl("span", badgeClass, badgeLabel));
      meta.appendChild(createEl("span", "text-muted", timeStr || formatTime(new Date())));
      bubble.appendChild(meta);
      scrollToBottom();
    }

    function renderAiError(bubble, message) {
      bubble.classList.remove("assistant-msg__bubble--loading");
      bubble.innerHTML = "";
      bubble.appendChild(
        createEl("p", "assistant-msg__text", message || "Không thể kết nối trợ lý AI lúc này. Vui lòng thử lại.")
      );
      scrollToBottom();
    }

    function hydrateChatStream() {
      historyItems = loadHistoryFromStorage();
      chatStream.innerHTML = "";
      if (initialGreetingNode) {
        chatStream.appendChild(initialGreetingNode.cloneNode(true));
      }
      historyItems.forEach(function (entry) {
        if (entry.role === "user") {
          renderUserMessage(entry.text || "", entry.modeLabel || "Hỏi đáp StudyMate", entry.time);
        } else if (entry.role === "ai" && entry.data) {
          var bubble = appendAiBubbleShell(false);
          renderAiResult(bubble, entry.data, entry.time, entry);
        }
      });
      scrollToBottom();
    }

    function resetConversation() {
      historyItems = [];
      saveHistoryToStorage();
      chatStream.innerHTML = "";
      if (initialGreetingNode) {
        chatStream.appendChild(initialGreetingNode.cloneNode(true));
      }
      scrollToBottom();
      promptInput.focus();
    }

    if (resetBtn) {
      resetBtn.addEventListener("click", resetConversation);
    }

    async function sendCustomRequest(endpoint, bodyParams, displayText, modeLabel) {
      if (isSending) return;
      isSending = true;
      syncSendButton();

      var userTime = formatTime(new Date());
      renderUserMessage(displayText, modeLabel, userTime);
      historyItems.push({
        role: "user",
        text: displayText,
        modeLabel: modeLabel,
        time: userTime,
      });
      saveHistoryToStorage();

      var loadingBubble = appendAiBubbleShell(true);

      var csrf = getCsrfToken();
      if (csrf) bodyParams.append("_csrf", csrf);

      try {
        var res = await fetch(endpoint, {
          method: "POST",
          headers: { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" },
          body: bodyParams.toString(),
          credentials: "same-origin",
        });
        var payload = await res.json();
        if (!res.ok) {
          renderAiError(loadingBubble, payload && payload.message);
        } else {
          var aiTime = formatTime(new Date());
          var aiEntry = {
            role: "ai",
            data: payload,
            time: aiTime,
          };
          historyItems.push(aiEntry);
          saveHistoryToStorage();
          renderAiResult(loadingBubble, payload, aiTime, aiEntry);
        }
      } catch (err) {
        renderAiError(loadingBubble, "Mất kết nối tới máy chủ. Vui lòng thử lại.");
      } finally {
        isSending = false;
        syncSendButton();
        promptInput.focus();
      }
    }

    async function sendPrompt(mode, rawText, groupName) {
      var cleanText = (rawText || "").trim();
      if (!cleanText || isSending) return;

      var isChecklist = mode === "checklist";
      var safeGroup = (groupName || "Nhóm học").trim() || "Nhóm học";
      var displayText = isChecklist ? "[" + safeGroup + "]\n" + cleanText : cleanText;
      var modeLabel = isChecklist ? "Tóm tắt chat thành checklist" : "Hỏi đáp StudyMate";

      var params = new URLSearchParams();
      var endpoint;
      if (isChecklist) {
        endpoint = form.getAttribute("data-checklist-api");
        params.append("groupName", safeGroup);
        params.append("chatContent", cleanText);
      } else {
        endpoint = form.getAttribute("data-ask-api");
        params.append("question", cleanText);
      }

      await sendCustomRequest(endpoint, params, displayText, modeLabel);
    }

    modeButtons.forEach(function (btn) {
      btn.addEventListener("click", function () {
        setMode(btn.getAttribute("data-mode"));
        promptInput.focus();
      });
    });

    presetButtons.forEach(function (chip) {
      chip.addEventListener("click", function () {
        var mode = chip.getAttribute("data-preset-mode");
        var text = chip.getAttribute("data-preset-prompt");
        var group = chip.getAttribute("data-preset-group");
        sendPrompt(mode, text, group);
      });
    });

    promptInput.addEventListener("input", function () {
      autoResizeTextarea();
      syncSendButton();
    });

    promptInput.addEventListener("keydown", function (e) {
      if (e.key === "Enter" && !e.shiftKey) {
        e.preventDefault();
        if (!sendBtn.disabled) form.requestSubmit();
      }
    });

    form.addEventListener("submit", function (e) {
      e.preventDefault();
      var text = promptInput.value;
      var group = groupInput ? groupInput.value : "Nhóm học";
      if (!text.trim() || isSending) return;
      promptInput.value = "";
      autoResizeTextarea();
      syncSendButton();
      sendPrompt(currentMode, text, group);
    });

    // Khôi phục lịch sử phiên chat khi mở trang hoặc quay lại bằng nút Back (bfcache)
    hydrateChatStream();
    window.addEventListener("pageshow", function (e) {
      if (e.persisted) {
        hydrateChatStream();
      }
    });

    autoResizeTextarea();
    syncSendButton();
  }

  document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll('form[action$="/logout"]').forEach(function (logoutForm) {
      logoutForm.addEventListener("submit", clearAllAssistantHistory);
    });

    var roots = document.querySelectorAll("[data-assistant-root]");
    roots.forEach(initAssistantRoot);
  });
})();
