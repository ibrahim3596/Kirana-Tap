interface KiranaTapMarkProps {
  size?: number;
  className?: string;
}

export function KiranaTapMark({ size = 32, className }: KiranaTapMarkProps) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 24 24"
      width={size}
      height={size}
      className={className}
      aria-hidden="true"
      focusable="false"
    >
      <path
        fill="#1C221B"
        d="M5,0 L19,0 Q24,0 24,5 L24,19 Q24,24 19,24 L5,24 Q0,24 0,19 L0,5 Q0,0 5,0 Z"
      />
      <path
        fill="#F8F9F2"
        d="M6.5,5.5 L17.5,5.5 L19,8.5 Q17.25,10.5 15.5,8.5 Q13.75,10.5 12,8.5 Q10.25,10.5 8.5,8.5 Q6.75,10.5 5,8.5 Z"
      />
      <path
        fill="none"
        stroke="#D97706"
        strokeWidth="1.1"
        strokeLinecap="round"
        d="M18.2,4.6 L18.8,3.1"
      />
      <path
        fill="none"
        stroke="#D97706"
        strokeWidth="1.1"
        strokeLinecap="round"
        d="M19.3,5.4 L20.7,4.2"
      />
      <path
        fill="none"
        stroke="#D97706"
        strokeWidth="1.1"
        strokeLinecap="round"
        d="M19.8,6.7 L21.3,6.3"
      />
      <path
        fill="none"
        stroke="#F8F9F2"
        strokeWidth="1.45"
        strokeLinecap="round"
        strokeLinejoin="round"
        d="M8.8,12.2 L15.2,12.2"
      />
      <path
        fill="none"
        stroke="#F8F9F2"
        strokeWidth="1.45"
        strokeLinecap="round"
        strokeLinejoin="round"
        d="M8.8,14.6 L14.6,14.6"
      />
      <path
        fill="none"
        stroke="#F8F9F2"
        strokeWidth="1.45"
        strokeLinecap="round"
        strokeLinejoin="round"
        d="M10.6,12.2 C12.8,12.2 14,13.3 14,14.6 C14,16.1 12.6,17.2 9.8,17.2 L13.8,20.2"
      />
    </svg>
  );
}
