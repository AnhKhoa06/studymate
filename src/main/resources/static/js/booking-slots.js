(function () {
  var room = document.getElementById("bookingRoomId");
  var dateInput = document.getElementById("bookingDate");
  var slot = document.getElementById("bookingSlot");
  var startHidden = document.getElementById("bookingStartTime");
  var endHidden = document.getElementById("bookingEndTime");
  var box = document.getElementById("roomSlotsHint");
  if (!room || !dateInput || !slot || !startHidden || !endHidden) return;

  var busy = [];

  function pad(n) {
    return n < 10 ? "0" + n : "" + n;
  }

  function todayIso() {
    var d = new Date();
    return (
      d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate())
    );
  }

  function nowHhmm() {
    var d = new Date();
    return pad(d.getHours()) + ":" + pad(d.getMinutes());
  }

  function formatDate(iso) {
    var p = iso.split("-");
    return p[2] + "/" + p[1] + "/" + p[0];
  }

  // Điền 2 ô ẩn startTime/endTime từ ngày và ca đã chọn
  function syncHidden() {
    if (dateInput.value && slot.value) {
      var parts = slot.value.split("-");
      startHidden.value = dateInput.value + "T" + parts[0];
      endHidden.value = dateInput.value + "T" + parts[1];
    } else {
      startHidden.value = "";
      endHidden.value = "";
    }
  }

  // Làm xám các ca đã qua hoặc đã bận
  function refreshOptions() {
    var today = todayIso();
    var date = dateInput.value;
    var now = nowHhmm();
    Array.prototype.forEach.call(slot.options, function (opt) {
      if (!opt.value) return;
      if (!opt.dataset.label) opt.dataset.label = opt.textContent;
      var p = opt.value.split("-");
      var reason = "";
      if (date && (date < today || (date === today && p[0] <= now))) {
        reason = " · đã qua";
      } else if (
        busy.some(function (b) {
          return p[0] < b.end && p[1] > b.start;
        })
      ) {
        reason = " · đã bận";
      }
      opt.disabled = reason !== "";
      opt.textContent = opt.dataset.label + reason;
    });
    if (slot.selectedIndex > 0 && slot.options[slot.selectedIndex].disabled) {
      slot.selectedIndex = 0;
    }
    syncHidden();
  }

  function loadBusy() {
    busy = [];
    var roomId = room.value;
    var date = dateInput.value;
    if (!roomId || !date) {
      if (box) box.hidden = true;
      refreshOptions();
      return;
    }
    if (!box) {
      refreshOptions();
      return;
    }
    var url =
      box.getAttribute("data-url") +
      "?roomId=" +
      encodeURIComponent(roomId) +
      "&date=" +
      encodeURIComponent(date);
    fetch(url, {
      headers: { Accept: "application/json" },
      credentials: "same-origin",
    })
      .then(function (r) {
        return r.ok ? r.json() : [];
      })
      .then(function (slots) {
        busy = slots;
        box.hidden = false;
        if (!slots.length) {
          box.textContent =
            "Phòng này còn trống cả ngày " + formatDate(date) + ".";
        } else {
          box.textContent =
            "Ngày " +
            formatDate(date) +
            " phòng đã bận: " +
            slots
              .map(function (s) {
                return s.start + " - " + s.end;
              })
              .join(", ") +
            ". Các ca trùng giờ đã bị làm xám.";
        }
        refreshOptions();
      })
      .catch(function () {
        busy = [];
        box.hidden = true;
        refreshOptions();
      });
  }

  function init() {
    dateInput.min = todayIso();
    // Khôi phục giá trị khi trang hiển thị lại sau lỗi, hoặc khi đi từ trang lịch phòng trống
    var s = startHidden.value;
    var e = endHidden.value;
    if (s && s.length >= 16) {
      dateInput.value = s.substring(0, 10);
      if (e && e.length >= 16) {
        var key = s.substring(11, 16) + "-" + e.substring(11, 16);
        slot.value = key;
        if (!slot.value) {
          var custom = document.createElement("option");
          custom.value = key;
          custom.textContent = s.substring(11, 16) + " - " + e.substring(11, 16);
          slot.appendChild(custom);
          slot.value = key;
        }
      }
    }
    if (!slot.value) {
      slot.selectedIndex = 0;
    }
    loadBusy();
  }

  room.addEventListener("change", loadBusy);
  dateInput.addEventListener("change", loadBusy);
  slot.addEventListener("change", syncHidden);
  init();
})();
