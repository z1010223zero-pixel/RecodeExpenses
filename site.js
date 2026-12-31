const choices = document.querySelectorAll('[data-shot]');
const preview = document.querySelector('#preview');
for (const choice of choices) {
  choice.addEventListener('click', () => {
    for (const item of choices) item.setAttribute('aria-pressed', String(item === choice));
    preview.alt = choice.firstChild.textContent;
    preview.src = choice.dataset.shot;
  });
}
