(function () {
    const modal = document.getElementById('studentConfirmModal');
    const titleEl = document.getElementById('studentConfirmTitle');
    const messageEl = document.getElementById('studentConfirmMessage');
    const okBtn = document.getElementById('studentConfirmOk');
    const cancelBtn = document.getElementById('studentConfirmCancel');
    const closeBtn = document.getElementById('studentConfirmClose');

    if (!modal || !messageEl || !okBtn) return;

    let pendingForm = null;

    function openConfirm(form) {
        pendingForm = form;
        if (titleEl) {
            titleEl.textContent = form.getAttribute('data-confirm-title') || 'Xác nhận thao tác';
        }
        messageEl.textContent = form.getAttribute('data-confirm') || 'Bạn có chắc chắn muốn thực hiện thao tác này?';
        modal.removeAttribute('hidden');
        okBtn.focus();
    }

    function closeConfirm() {
        modal.setAttribute('hidden', '');
        pendingForm = null;
    }

    document.addEventListener('submit', function (e) {
        const form = e.target;
        if (!(form instanceof HTMLFormElement)) return;
        const confirmMsg = form.getAttribute('data-confirm');
        if (!confirmMsg) return;

        // Tránh lặp lại khi đã xác nhận từ popup
        if (form.dataset.confirmed === 'true') {
            delete form.dataset.confirmed;
            return;
        }

        e.preventDefault();
        openConfirm(form);
    });

    okBtn.addEventListener('click', function () {
        if (!pendingForm) return;
        const formToSubmit = pendingForm;
        formToSubmit.dataset.confirmed = 'true';
        closeConfirm();
        formToSubmit.submit();
    });

    if (cancelBtn) cancelBtn.addEventListener('click', closeConfirm);
    if (closeBtn) closeBtn.addEventListener('click', closeConfirm);

    modal.addEventListener('click', function (e) {
        if (e.target === modal) closeConfirm();
    });

    document.addEventListener('keydown', function (e) {
        if (e.key === 'Escape' && !modal.hasAttribute('hidden')) {
            closeConfirm();
        }
    });
})();
