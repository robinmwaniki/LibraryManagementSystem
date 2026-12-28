document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll("[data-password-toggle]").forEach(function (button) {
        const input = document.getElementById(button.getAttribute("data-password-toggle"));
        if (!input) return;
        button.addEventListener("click", function () {
            const visible = input.type === "password";
            input.type = visible ? "text" : "password";
            button.setAttribute("aria-pressed", String(visible));
            button.setAttribute("aria-label", visible ? "Hide password" : "Show password");
            const label = button.querySelector(".password-toggle-label");
            if (label) label.textContent = visible ? "Hide" : "Show";
            input.focus();
        });
    });
});