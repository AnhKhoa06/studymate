(function () {
    const facultySelect = document.getElementById('matchingFaculty');
    const subjectHiddenInput = document.getElementById('matchingSubject');
    const subjectSearchInput = document.getElementById('matchingSubjectSearch');
    const subjectListEl = document.getElementById('matchingSubjectList');

    const detailSubjectCode = document.getElementById('detailSubjectCode');
    const detailSubjectName = document.getElementById('detailSubjectName');
    const detailSubjectList = document.getElementById('detailSubjectList');

    const aiQueryInput = document.getElementById('matchingAiQuery');
    const searchForm = document.getElementById('matchingSearchForm');
    const csrfInput = document.getElementById('matchingCsrfToken');

    function normalizeText(str) {
        if (!str) return '';
        return str
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .replace(/đ/g, 'd')
            .replace(/Đ/g, 'D')
            .toLowerCase()
            .trim();
    }

    function setupSearchableSubject(options) {
        const inputEl = options.inputEl;
        const listEl = options.listEl;
        const onSelect = options.onSelect;
        const onInputSync = options.onInputSync;
        if (!inputEl || !listEl) return null;

        let items = options.initialItems || [];

        function render(filterText) {
            listEl.innerHTML = '';
            const needle = normalizeText(filterText);
            const filtered = needle
                ? items.filter(function (item) {
                    return normalizeText(item.code + ' ' + item.name).includes(needle);
                })
                : items;

            if (options.allowAll && !needle) {
                const allLi = document.createElement('li');
                allLi.className = 'searchable-select__item';
                allLi.textContent = '-- Tất cả môn --';
                allLi.addEventListener('mousedown', function (e) {
                    e.preventDefault();
                    inputEl.value = '';
                    if (onSelect) onSelect({ code: '', name: '' });
                    closeList();
                });
                listEl.appendChild(allLi);
            }

            if (filtered.length === 0) {
                const emptyLi = document.createElement('li');
                emptyLi.className = 'searchable-select__item searchable-select__item--custom';
                emptyLi.textContent = needle
                    ? 'Không thấy môn khớp — dùng từ khóa "' + inputEl.value.trim() + '"'
                    : 'Chưa có môn học trong danh mục';
                emptyLi.addEventListener('mousedown', function (e) {
                    e.preventDefault();
                    closeList();
                });
                listEl.appendChild(emptyLi);
                return;
            }

            filtered.slice(0, 60).forEach(function (item) {
                const li = document.createElement('li');
                li.className = 'searchable-select__item';
                li.textContent = item.code && item.name ? (item.code + ' · ' + item.name) : (item.name || item.code);
                li.addEventListener('mousedown', function (e) {
                    e.preventDefault();
                    if (onSelect) onSelect(item);
                    closeList();
                });
                listEl.appendChild(li);
            });
        }

        function openList() {
            render(inputEl.value);
            listEl.classList.add('searchable-select__list--open');
        }

        function closeList() {
            listEl.classList.remove('searchable-select__list--open');
        }

        inputEl.addEventListener('focus', openList);
        inputEl.addEventListener('click', openList);
        inputEl.addEventListener('input', function () {
            if (onInputSync) onInputSync(inputEl.value);
            openList();
        });
        inputEl.addEventListener('blur', function () {
            setTimeout(closeList, 150);
        });

        return {
            setItems: function (newItems) {
                items = newItems || [];
                if (listEl.classList.contains('searchable-select__list--open')) {
                    render(inputEl.value);
                }
            }
        };
    }

    function readDomSubjectOptions(listEl) {
        if (!listEl) return [];
        const arr = [];
        listEl.querySelectorAll('li[data-code], li[data-name]').forEach(function (li) {
            const code = (li.getAttribute('data-code') || '').trim();
            const name = (li.getAttribute('data-name') || '').trim();
            if (code || name) {
                arr.push({ code: code, name: name });
            }
        });
        return arr;
    }

    // 1. Searchable dropdown cho o Mon hoc tren trang list.html
    if (subjectSearchInput && subjectHiddenInput && subjectListEl) {
        const listController = setupSearchableSubject({
            inputEl: subjectSearchInput,
            listEl: subjectListEl,
            allowAll: true,
            initialItems: readDomSubjectOptions(subjectListEl),
            onSelect: function (item) {
                subjectHiddenInput.value = item.code || item.name || '';
                subjectSearchInput.value = item.code && item.name
                    ? (item.code + ' · ' + item.name)
                    : (item.name || item.code || '');
            },
            onInputSync: function (rawValue) {
                subjectHiddenInput.value = rawValue.trim();
            }
        });

        if (facultySelect && listController) {
            facultySelect.addEventListener('change', async function () {
                const faculty = facultySelect.value || '';
                subjectHiddenInput.value = '';
                subjectSearchInput.value = '';
                try {
                    const res = await fetch('/matching/subjects?faculty=' + encodeURIComponent(faculty));
                    if (!res.ok) return;
                    const data = await res.json();
                    const mapped = data
                        .map(function (sub) {
                            const code = (sub && (sub.subjectCode || sub.code)) ? String(sub.subjectCode || sub.code).trim() : '';
                            const name = (sub && (sub.subjectName || sub.name)) ? String(sub.subjectName || sub.name).trim() : '';
                            return { code: code, name: name };
                        })
                        .filter(function (item) {
                            return item.code || item.name;
                        });
                    listController.setItems(mapped);
                } catch (e) {
                    // Bo qua loi mang tam thoi
                }
            });
        }
    }

    // 2. Searchable dropdown cho Ma mon -> tu dien Ten mon tren trang detail.html
    if (detailSubjectCode && detailSubjectList) {
        setupSearchableSubject({
            inputEl: detailSubjectCode,
            listEl: detailSubjectList,
            allowAll: false,
            initialItems: readDomSubjectOptions(detailSubjectList),
            onSelect: function (item) {
                detailSubjectCode.value = item.code || '';
                if (detailSubjectName && item.name) {
                    detailSubjectName.value = item.name;
                }
            }
        });
    }

    // 3. Chip goi y AI
    document.querySelectorAll('.js-ai-chip').forEach(function (chip) {
        chip.addEventListener('click', function () {
            if (aiQueryInput && searchForm) {
                aiQueryInput.value = chip.getAttribute('data-query') || '';
                searchForm.submit();
            }
        });
    });

    // 4. Toggle form tao nhom moi
    document.querySelectorAll('.js-toggle-create').forEach(function (btn) {
        btn.addEventListener('click', function () {
            const container = btn.closest('.matching-stub, .matching-detail-section');
            const panel = container ? container.querySelector('.matching-create-panel') : null;
            if (!panel) return;
            panel.hidden = !panel.hidden;
        });
    });

    // 5. AI phan tich do hop
    document.querySelectorAll('.js-ai-explain').forEach(function (btn) {
        btn.addEventListener('click', async function () {
            const candidateId = btn.getAttribute('data-candidate-id');
            const container = btn.closest('.matching-card, .matching-detail-section');
            const resultEl = container ? container.querySelector('.matching-ai-result') : null;
            if (!candidateId || !resultEl) return;

            btn.disabled = true;
            const originalText = btn.textContent;
            btn.textContent = 'AI đang phân tích...';
            resultEl.hidden = false;
            resultEl.textContent = 'Đang tổng hợp nhận xét phù hợp...';

            try {
                const headers = { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' };
                if (csrfInput && csrfInput.value) {
                    const headerName = csrfInput.getAttribute('data-header') || 'X-CSRF-TOKEN';
                    headers[headerName] = csrfInput.value;
                }
                const res = await fetch('/matching/ai-explain', {
                    method: 'POST',
                    headers: headers,
                    body: 'candidateUserId=' + encodeURIComponent(candidateId)
                });
                if (!res.ok) {
                    resultEl.textContent = 'Không thể phân tích lúc này. Vui lòng thử lại sau.';
                    return;
                }
                const data = await res.json();
                resultEl.textContent = data.answer || 'Chưa có nhận xét từ AI.';
            } catch (e) {
                resultEl.textContent = 'Lỗi kết nối khi gọi trợ lý AI.';
            } finally {
                btn.disabled = false;
                btn.textContent = originalText;
            }
        });
    });
})();
