// Author: vishrut.bhushan
// User avatar dropdown showing identity and role information

import React, { useState, useEffect, useRef } from 'react';
import { useSelector } from 'react-redux';
import { RootState } from '../store';
import PersonIcon from '@mui/icons-material/Person';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import './UserProfile.css';

/** User avatar dropdown showing name, email, and role. */
const UserProfile: React.FC = () => {
  const { user } = useSelector((state: RootState) => state.auth);
  const [isOpen, setIsOpen] = useState(false);
  const dropdownRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (dropdownRef.current && !dropdownRef.current.contains(event.target as Node)) {
        setIsOpen(false);
      }
    };

    if (isOpen) {
      document.addEventListener('mousedown', handleClickOutside);
    }

    return () => {
      document.removeEventListener('mousedown', handleClickOutside);
    };
  }, [isOpen]);

  if (!user) return null;

  const fullName = `${user.firstName ?? ''} ${user.lastName ?? ''}`.trim();
  const emailName = user.email?.split('@')[0] ?? '';
  const displayName = fullName || emailName || 'User';

  return (
    <div className="user-profile" ref={dropdownRef}>
      <button 
        className="user-profile-btn" 
        onClick={() => setIsOpen(!isOpen)}
        aria-expanded={isOpen}
        aria-haspopup="true"
      >
        <div className="user-avatar">
          <PersonIcon />
        </div>
        <span className="user-name">{displayName}</span>
        <ExpandMoreIcon className={`dropdown-arrow ${isOpen ? 'open' : ''}`} />
      </button>

      {isOpen && (
        <div className="user-profile-dropdown">
          <div className="user-info-section">
            <div className="user-info-row">
              <span className="info-label">Name:</span>
              <span className="info-value">{displayName}</span>
            </div>
            <div className="user-info-row">
              <span className="info-label">Email:</span>
              <span className="info-value">{user.email}</span>
            </div>
            <div className="user-info-row">
              <span className="info-label">Role:</span>
              <span className="info-value role-badge">{user.role}</span>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default UserProfile;
