(function () {
    "use strict";

    var peakHoursChart = null;
    var statusChart = null;

    function readThemePalette() {
        var styles = getComputedStyle(document.documentElement);
        return {
            text: styles.getPropertyValue("--text").trim() || "#0f172a",
            textMuted: styles.getPropertyValue("--text-muted").trim() || "#64748b",
            borderLight: styles.getPropertyValue("--border-light").trim() || "#e2e8f0",
            primary: styles.getPropertyValue("--primary").trim() || "#0284c7",
            accent: styles.getPropertyValue("--accent").trim() || "#ea580c",
            danger: styles.getPropertyValue("--danger").trim() || "#dc2626",
            approved: styles.getPropertyValue("--status-approved-border").trim() || "#0d9488",
            checkedIn: styles.getPropertyValue("--status-checkin-border").trim() || styles.getPropertyValue("--primary").trim() || "#0284c7",
            pending: styles.getPropertyValue("--status-pending-border").trim() || "#d97706",
            noShow: styles.getPropertyValue("--status-noshow-border").trim() || styles.getPropertyValue("--danger").trim() || "#dc2626",
            surfaceRaised: styles.getPropertyValue("--surface-raised").trim() || "#ffffff"
        };
    }

    function formatHourLabel(hour) {
        return (hour < 10 ? "0" + hour : String(hour)) + ":00";
    }

    function renderCharts() {
        if (typeof window.Chart === "undefined") {
            return;
        }
        var palette = readThemePalette();
        renderPeakHoursChart(palette);
        renderBookingStatusChart(palette);
    }

    function renderPeakHoursChart(palette) {
        var canvas = document.getElementById("peakHoursChart");
        var source = document.getElementById("peakHoursSource");
        if (!canvas || !source) {
            return;
        }

        var items = source.querySelectorAll("[data-hour]");
        var labels = [];
        var values = [];
        for (var i = 0; i < items.length; i++) {
            var hour = parseInt(items[i].getAttribute("data-hour"), 10);
            var count = parseInt(items[i].getAttribute("data-count"), 10) || 0;
            labels.push(formatHourLabel(hour));
            values.push(count);
        }

        if (peakHoursChart) {
            peakHoursChart.destroy();
        }

        peakHoursChart = new window.Chart(canvas.getContext("2d"), {
            type: "bar",
            data: {
                labels: labels,
                datasets: [{
                    label: "Số lượt đặt phòng",
                    data: values,
                    backgroundColor: palette.primary,
                    borderRadius: 4,
                    maxBarThickness: 28
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: {
                        display: false
                    }
                },
                scales: {
                    x: {
                        ticks: { color: palette.textMuted },
                        grid: { display: false }
                    },
                    y: {
                        beginAtZero: true,
                        ticks: {
                            precision: 0,
                            color: palette.textMuted
                        },
                        grid: { color: palette.borderLight }
                    }
                }
            }
        });
    }

    function renderBookingStatusChart(palette) {
        var canvas = document.getElementById("bookingStatusChart");
        if (!canvas) {
            return;
        }

        var approved = parseInt(canvas.dataset.approved || "0", 10);
        var checkedIn = parseInt(canvas.dataset.checkedin || "0", 10);
        var completed = parseInt(canvas.dataset.completed || "0", 10);
        var pending = parseInt(canvas.dataset.pending || "0", 10);
        var cancelled = parseInt(canvas.dataset.cancelled || "0", 10);
        var rejected = parseInt(canvas.dataset.rejected || "0", 10);
        var noShow = parseInt(canvas.dataset.noshow || "0", 10);
        var total = approved + checkedIn + completed + pending + cancelled + rejected + noShow;

        if (statusChart) {
            statusChart.destroy();
        }

        var labels = ["Đã duyệt", "Đã check-in", "Đã trả phòng", "Chờ duyệt", "Đã hủy", "Đã từ chối", "Vắng mặt"];
        var data = [approved, checkedIn, completed, pending, cancelled, rejected, noShow];
        var colors = [
            palette.approved,
            palette.checkedIn,
            palette.primary,
            palette.pending,
            palette.textMuted,
            palette.accent,
            palette.noShow
        ];

        if (total === 0) {
            labels = ["Chưa có lượt đặt"];
            data = [1];
            colors = [palette.borderLight];
        }

        statusChart = new window.Chart(canvas.getContext("2d"), {
            type: "doughnut",
            data: {
                labels: labels,
                datasets: [{
                    data: data,
                    backgroundColor: colors,
                    borderColor: palette.surfaceRaised,
                    borderWidth: 2
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: {
                    legend: {
                        position: "bottom",
                        labels: {
                            color: palette.text,
                            boxWidth: 12,
                            padding: 12
                        }
                    },
                    tooltip: {
                        enabled: total > 0
                    }
                }
            }
        });
    }

    document.addEventListener("DOMContentLoaded", function () {
        renderCharts();

        var observer = new MutationObserver(function (mutations) {
            for (var i = 0; i < mutations.length; i++) {
                if (mutations[i].attributeName === "data-theme") {
                    renderCharts();
                    break;
                }
            }
        });
        observer.observe(document.documentElement, { attributes: true });
    });
})();
