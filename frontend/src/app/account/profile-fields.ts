import { Component, input } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { skills, type Skill } from '../core/models';

export function profileForm(builder: FormBuilder) {
  const form = builder.nonNullable;
  return form.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    phoneNumber: ['', [Validators.required, Validators.maxLength(40)]],
    homeAddress: ['', [Validators.required, Validators.maxLength(300)]],
    dateOfBirth: ['', Validators.required],
    skillLevel: form.control<Skill>('BEGINNER', Validators.required),
    emergencyContact: form.group({
      name: ['', [Validators.required, Validators.maxLength(120)]],
      phoneNumber: ['', [Validators.required, Validators.maxLength(40)]],
    }),
  });
}

@Component({
  selector: 'cairn-profile-fields',
  standalone: true,
  imports: [ReactiveFormsModule],
  template: `
    <div [formGroup]="form()" class="form-grid">
      <label>Nom complet <input formControlName="name" autocomplete="name" required maxlength="120"></label>
      <label>Téléphone <input type="tel" formControlName="phoneNumber" autocomplete="tel" required maxlength="40"></label>
      <label class="full">Adresse <input formControlName="homeAddress" autocomplete="street-address" required maxlength="300"></label>
      <label>Date de naissance <input type="date" formControlName="dateOfBirth" autocomplete="bday" required></label>
      <label>Niveau d’habileté
        <select formControlName="skillLevel" required>
          @for (skill of options; track skill) { <option [value]="skill">{{ labels[skill] }}</option> }
        </select>
      </label>
      <fieldset class="full form-grid" formGroupName="emergencyContact">
        <legend>Contact d’urgence</legend>
        <label>Nom du contact <input formControlName="name" maxlength="120" required></label>
        <label>Téléphone du contact <input type="tel" formControlName="phoneNumber" maxlength="40" required></label>
      </fieldset>
    </div>
  `,
})
export class ProfileFields {
  readonly form = input.required<ReturnType<typeof profileForm>>();
  readonly labels = skills;
  readonly options = Object.keys(skills) as Skill[];
}
