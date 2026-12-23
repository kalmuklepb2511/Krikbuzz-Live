export default function Alert({ text, onClose }) {
  if (!text) return null;
  return (
    <div className="alert" role="alert">
      <span>{text}</span>
      <button onClick={onClose} aria-label="Dismiss message">×</button>
    </div>
  );
}
